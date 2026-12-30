package `in`.karnage.blink.hid

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import java.util.UUID

/**
 * Reads live battery % over standard Bluetooth LE GATT Battery Service (0x180F / 0x2A19)
 * from a paired Karnage Blink ("KARNAGE M").
 */
class BleBatteryService(
    private val context: Context,
    private val onBatteryRead: (Int, String) -> Unit,
    private val onLog: (String) -> Unit,
) {
    private val batteryServiceUuid = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
    private val batteryCharUuid = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
    private var gatt: BluetoothGatt? = null

    @SuppressLint("MissingPermission")
    fun readPairedBattery() {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            onLog("Bluetooth is turned off.")
            return
        }

        val bonded: List<BluetoothDevice> = try {
            adapter.bondedDevices.filter { d ->
                val n = d.name.orEmpty()
                n.contains("KARNAGE", ignoreCase = true) || n.contains("BLINK", ignoreCase = true)
            }
        } catch (e: SecurityException) {
            onLog("Bluetooth permission required.")
            return
        }

        val device = bonded.firstOrNull()
        if (device == null) {
            onLog("No paired KARNAGE mouse found in Bluetooth settings.")
            return
        }

        onLog("Connecting BLE GATT to ${device.name}...")
        gatt?.close()
        gatt = device.connectGatt(context, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    g.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    g.close()
                }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                val svc = g.getService(batteryServiceUuid)
                val ch = svc?.getCharacteristic(batteryCharUuid)
                if (ch != null) {
                    g.readCharacteristic(ch)
                } else {
                    onLog("BLE Battery Service (0x180F) not found.")
                    g.disconnect()
                }
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicRead(
                g: BluetoothGatt,
                ch: BluetoothGattCharacteristic,
                status: Int,
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS && ch.uuid == batteryCharUuid) {
                    val value = ch.value
                    if (value != null && value.isNotEmpty()) {
                        val percent = (value[0].toInt() and 0xFF).coerceIn(0, 100)
                        onBatteryRead(percent, device.name ?: "KARNAGE M")
                        onLog("Live BLE Battery: $percent% (${device.name})")
                    }
                }
                g.disconnect()
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun close() {
        try {
            gatt?.close()
        } catch (_: Exception) {
        }
        gatt = null
    }
}
