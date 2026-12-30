package `in`.karnage.blink.hid

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import `in`.karnage.blink.model.ConnectionKind
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class T331UsbService(
    private val context: Context,
    private val onConnectionChanged: (ConnectionKind, String) -> Unit,
    private val onInfoReceived: (T331Protocol.InfoReply) -> Unit,
    private val onDpiChanged: (Int, Int) -> Unit,
    private val onLog: (String) -> Unit,
) {
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val listening = AtomicBoolean(false)
    private val commandInFlight = AtomicBoolean(false)

    private var activeDevice: UsbDevice? = null
    private var connection: UsbDeviceConnection? = null
    private var hidInterface: UsbInterface? = null
    private var epOut: UsbEndpoint? = null
    private var epIn: UsbEndpoint? = null

    private val permAction = "${context.packageName}.USB_PERMISSION"

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                permAction -> {
                    val device = getDeviceExtra(intent)
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (granted && device != null) {
                        openDevice(device)
                    } else {
                        onLog("USB permission denied.")
                    }
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> scanAndConnect()
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val detached = getDeviceExtra(intent)
                    if (detached != null && detached.deviceId == activeDevice?.deviceId) {
                        disconnect()
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getDeviceExtra(intent: Intent): UsbDevice? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }

    fun register() {
        val filter = IntentFilter().apply {
            addAction(permAction)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(usbReceiver, filter)
        }
    }

    fun unregister() {
        disconnect()
        try {
            context.unregisterReceiver(usbReceiver)
        } catch (_: Exception) {
        }
        ioExecutor.shutdownNow()
    }

    fun scanAndConnect() {
        val target = usbManager.deviceList.values.firstOrNull { isT331Device(it) }
        if (target == null) {
            onConnectionChanged(ConnectionKind.DISCONNECTED, "No USB/2.4GHz T331 dongle found.")
            return
        }

        if (usbManager.hasPermission(target)) {
            openDevice(target)
        } else {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val permIntent = Intent(permAction).setPackage(context.packageName)
            val pi = PendingIntent.getBroadcast(context, 0, permIntent, flags)
            onLog("Requesting USB permission for ${target.vendorId.toString(16)}:${target.productId.toString(16)}...")
            usbManager.requestPermission(target, pi)
        }
    }

    private fun isT331Device(d: UsbDevice): Boolean =
        (d.vendorId == T331Protocol.USB_VID && d.productId == T331Protocol.USB_PID) ||
            (d.vendorId == T331Protocol.RF_VID && d.productId == T331Protocol.RF_PID)

    private fun openDevice(device: UsbDevice) {
        disconnect()
        val conn = usbManager.openDevice(device) ?: run {
            onLog("Failed to open USB device.")
            return
        }

        // Locate MI_02 (vendor HID interface id 2, class HID)
        val iface = (0 until device.interfaceCount)
            .map { device.getInterface(it) }
            .firstOrNull { it.id == 2 && it.interfaceClass == UsbConstants.USB_CLASS_HID }
            ?: (0 until device.interfaceCount)
                .map { device.getInterface(it) }
                .firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_HID && it.endpointCount >= 2 }

        if (iface == null || !conn.claimInterface(iface, true)) {
            conn.close()
            onLog("Could not claim MI_02 vendor HID interface.")
            return
        }

        var inEp: UsbEndpoint? = null
        var outEp: UsbEndpoint? = null
        for (i in 0 until iface.endpointCount) {
            val ep = iface.getEndpoint(i)
            if (ep.direction == UsbConstants.USB_DIR_IN) inEp = ep
            if (ep.direction == UsbConstants.USB_DIR_OUT) outEp = ep
        }

        activeDevice = device
        connection = conn
        hidInterface = iface
        epIn = inEp
        epOut = outEp

        val kind = if (device.vendorId == T331Protocol.USB_VID) {
            ConnectionKind.USB_WIRED
        } else {
            ConnectionKind.WIRELESS_24G
        }
        onConnectionChanged(kind, "Connected (${kind.label}) — querying T331...")
        sendPacket(T331Protocol.getDeviceInfo(), "GetDeviceInfo (0x10)")
        startNotifyLoop()
    }

    fun disconnect() {
        listening.set(false)
        try {
            hidInterface?.let { connection?.releaseInterface(it) }
            connection?.close()
        } catch (_: Exception) {
        }
        connection = null
        hidInterface = null
        epIn = null
        epOut = null
        activeDevice = null
        onConnectionChanged(ConnectionKind.DISCONNECTED, "Disconnected.")
    }

    fun sendPacket(packet: ByteArray, label: String) {
        val conn = connection ?: run {
            onLog("Saved locally ($label — no USB/2.4GHz connected).")
            return
        }
        val outEp = epOut
        val inEp = epIn

        ioExecutor.execute {
            commandInFlight.set(true)
            try {
                // Try Interrupt/Bulk OUT first (32B without Report ID, then 33B),
                // then fall back to standard USB HID SET_REPORT controlTransfer (0x21, 0x09).
                val payload32 = if (packet.size == 33 && packet[0] == 0.toByte()) {
                    packet.copyOfRange(1, 33)
                } else {
                    packet
                }
                val ifaceId = hidInterface?.id ?: 2

                var sent = -1
                if (outEp != null) {
                    sent = conn.bulkTransfer(outEp, payload32, payload32.size, 500)
                    if (sent <= 0) {
                        sent = conn.bulkTransfer(outEp, packet, packet.size, 500)
                    }
                }
                if (sent <= 0) {
                    sent = conn.controlTransfer(0x21, 0x09, 0x0200, ifaceId, payload32, payload32.size, 500)
                }
                if (sent <= 0) {
                    sent = conn.controlTransfer(0x21, 0x09, 0x0200, ifaceId, packet, packet.size, 500)
                }

                if (sent <= 0) {
                    val epInfo = "out=${outEp?.maxPacketSize ?: -1}/t${outEp?.type ?: -1} in=${inEp?.maxPacketSize ?: -1} if=$ifaceId"
                    onLog("Write failed: $label (ret=$sent, $epInfo)")
                    return@execute
                }

                if (inEp != null) {
                    val rxRaw = ByteArray(maxOf(inEp.maxPacketSize, 33))
                    val read = conn.bulkTransfer(inEp, rxRaw, rxRaw.size, 500)
                    if (read > 0) {
                        val rx = if (read == 32) {
                            byteArrayOf(0x00) + rxRaw.copyOfRange(0, 32)
                        } else {
                            rxRaw
                        }
                        if (packet[1] == T331Protocol.CMD_GET_INFO) {
                            val info = T331Protocol.parseInfoReply(rx)
                            if (info != null) {
                                onInfoReceived(info)
                                onLog("ACK OK: ${info.id} (FW ${info.fwText}) • ${info.batteryPercent}%")
                                return@execute
                            }
                        }
                        val ok = rx.size >= 3 && rx[2] == 0x00.toByte()
                        val err = rx.size >= 4 && rx[2] == 0x02.toByte() && rx[3] == 0xFF.toByte()
                        onLog(
                            when {
                                ok -> "ACK OK: $label"
                                err -> "NO ACK (02-FF): $label — check mouse is on 2.4G & awake"
                                else -> "TX OK: $label (read=${read}B)"
                            }
                        )
                        return@execute
                    }
                }
                onLog("TX OK: $label (${sent}B)")
            } catch (e: Exception) {
                onLog("USB error ($label): ${e.message}")
            } finally {
                commandInFlight.set(false)
            }
        }
    }

    private fun startNotifyLoop() {
        if (listening.getAndSet(true)) return
        Thread {
            while (listening.get()) {
                val conn = connection
                val inEp = epIn
                if (conn == null || inEp == null || commandInFlight.get()) {
                    try {
                        Thread.sleep(60)
                    } catch (_: InterruptedException) {
                        break
                    }
                    continue
                }
                val buf = ByteArray(maxOf(inEp.maxPacketSize, 33))
                val read = conn.bulkTransfer(inEp, buf, buf.size, 250)
                if (read > 0) {
                    val rx = if (read == 32) byteArrayOf(0x00) + buf.copyOfRange(0, 32) else buf
                    T331Protocol.parseDpiNotify(rx)?.let { (stageIdx, count) ->
                        onDpiChanged(stageIdx, count)
                    }
                }
            }
        }.apply {
            isDaemon = true
            name = "T331NotifyThread"
            start()
        }
    }
}
