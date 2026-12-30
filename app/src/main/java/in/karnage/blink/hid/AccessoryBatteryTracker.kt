package `in`.karnage.blink.hid

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class AccessoryItem(
    val id: String,
    val name: String,
    val kind: String, // TABLET, PEN, MOUSE, KEYBOARD, BUDS, OTHER
    val batteryPercent: Int, // -1 if unknown
    val isCharging: Boolean = false,
)

object AccessoryStore {
    private const val PREFS = "karnage_accessories"
    private const val KEY_LIST = "items_json"

    fun save(context: Context, items: List<AccessoryItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("kind", item.kind)
                    .put("bat", item.batteryPercent)
                    .put("chg", item.isCharging)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LIST, arr.toString())
            .apply()
    }

    fun load(context: Context): List<AccessoryItem> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LIST, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                AccessoryItem(
                    id = o.optString("id"),
                    name = o.optString("name", "Device"),
                    kind = o.optString("kind", "OTHER"),
                    batteryPercent = o.optInt("bat", -1),
                    isCharging = o.optBoolean("chg", false),
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

/**
 * Dynamically collects battery levels for:
 *  - Tablet itself (ACTION_BATTERY_CHANGED)
 *  - Karnage Blink mouse (live 2.4GHz / wired USB HID)
 *  - Connected Bluetooth devices (Optimus keyboard, OPPO Enco Buds2, KARNAGE M BT, etc.)
 *  - Lenovo / Moto Pen Pro (via ZUI / Lenovo pen battery broadcasts)
 */
class AccessoryBatteryTracker(
    private val context: Context,
    private val onUpdated: (List<AccessoryItem>) -> Unit,
) {
    private val btBatteries = mutableMapOf<String, Int>()
    private val btConnected = mutableSetOf<String>()
    private val gattQueue = ArrayDeque<BluetoothDevice>()
    private var activeGatt: BluetoothGatt? = null
    private var gattBusy = false
    private val gattLastTry = mutableMapOf<String, Long>()
    private var penBattery: Int = -1
    private var penCharging: Boolean = false
    private var penConnected: Boolean = false
    private var karnageUsbBattery: Int = -1
    private var karnageUsbCharging: Boolean = false
    private var karnageUsbConnected: Boolean = false
    private var registered = false

    private val svcBatteryUuid = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
    private val charBatteryUuid = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    publish()
                }
                "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED" -> {
                    val dev = getDeviceExtra(intent)
                    val level = intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1)
                    if (dev != null && level in 0..100) {
                        btBatteries[dev.address] = level
                        btConnected.add(dev.address)
                    }
                    publish()
                }
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    getDeviceExtra(intent)?.let { btConnected.add(it.address) }
                    publish()
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    getDeviceExtra(intent)?.let { btConnected.remove(it.address) }
                    publish()
                }
                "lenovo.intent.action.PEN_BATTERY_CHANGED",
                "com.zui.udevice.action.PEN_BATTERY_CHANGED" -> {
                    parsePenIntent(intent)
                    publish()
                }
            }
        }
    }

    private fun getDeviceExtra(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    private fun parsePenIntent(intent: Intent) {
        val extras = intent.extras ?: return
        val isBreak = extras.getBoolean("IS_BREAK", false) || extras.getBoolean("is_break", false)
        if (isBreak) {
            penConnected = false
            return
        }
        penConnected = true
        penCharging = extras.getBoolean("IS_CHARGE", false) ||
            extras.getBoolean("is_charge", false) ||
            extras.getInt("IS_CHARGE", 0) == 1

        val candidates = listOf("BATTERY_VALUE", "BATTERY_LEVEL", "battery_value", "battery_level", "level", "value")
        for (key in candidates) {
            if (extras.containsKey(key)) {
                val v = extras.getInt(key, -1)
                if (v in 0..100) {
                    penBattery = v
                    return
                }
            }
        }
        // Fallback: check any integer extra in 0..100 range
        for (key in extras.keySet()) {
            if (key.contains("bat", ignoreCase = true) || key.contains("level", ignoreCase = true)) {
                val v = try { extras.getInt(key, -1) } catch (_: Exception) { -1 }
                if (v in 0..100) {
                    penBattery = v
                    return
                }
            }
        }
    }

    fun register() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED")
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction("lenovo.intent.action.PEN_BATTERY_CHANGED")
            addAction("com.zui.udevice.action.PEN_BATTERY_CHANGED")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        registered = true
        refresh()
    }

    fun unregister() {
        if (!registered) return
        try { context.unregisterReceiver(receiver) } catch (_: Exception) {}
        try { activeGatt?.close() } catch (_: Exception) {}
        activeGatt = null
        gattBusy = false
        registered = false
    }

    fun updateKarnageUsb(connected: Boolean, batteryPercent: Int, isCharging: Boolean) {
        karnageUsbConnected = connected
        karnageUsbBattery = batteryPercent
        karnageUsbCharging = isCharging
        publish()
    }

    fun refresh() {
        publish()
    }

    @SuppressLint("MissingPermission")
    private fun publish() {
        val list = mutableListOf<AccessoryItem>()

        // 1. Tablet battery
        val batIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = batIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val tabPct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val tabChg = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        list.add(AccessoryItem("tablet", "Tablet", "TABLET", tabPct, tabChg))

        // 2. Karnage Blink via 2.4GHz / USB wired
        if (karnageUsbConnected) {
            list.add(AccessoryItem("karnage_usb", "Karnage", "MOUSE", karnageUsbBattery, karnageUsbCharging))
        }

        // 3. Connected Bluetooth devices (Optimus keyboard, Oppo Enco Buds2, Pen, KARNAGE M BT, etc.)
        val btMgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter? = btMgr?.adapter
        val seenNames = mutableSetOf<String>()
        if (karnageUsbConnected) seenNames.add("karnage")

        try {
            val bonded = adapter?.bondedDevices.orEmpty()
            for (dev in bonded) {
                val addr = dev.address ?: continue
                val isConn = isDeviceConnected(dev) || btConnected.contains(addr)
                if (!isConn) continue

                val rawName = try { dev.name } catch (_: Exception) { null } ?: "BT Device"
                val lower = rawName.lowercase()
                if (lower.contains("karnage") && seenNames.contains("karnage")) continue

                val kind = classifyDevice(dev, lower)
                val shortName = shortenName(rawName, kind)
                val bat = getReflectBatteryLevel(dev).takeIf { it in 0..100 }
                    ?: btBatteries[addr]
                    ?: if (kind == "PEN" && penBattery in 0..100) penBattery else -1

                if (bat in 0..100) {
                    btBatteries[addr] = bat
                } else {
                    // Fallback: queue a direct BLE GATT 0x180F/0x2A19 read (rate-limited to once per 30s per device)
                    enqueueGattBatteryRead(dev)
                }

                val key = shortName.lowercase()
                if (seenNames.add(key)) {
                    list.add(AccessoryItem(addr, shortName, kind, bat, kind == "PEN" && penCharging))
                }
            }
        } catch (_: SecurityException) {
            // BLUETOOTH_CONNECT not granted yet
        }

        // 4. Pen fallback via Lenovo global setting if connected and not already listed as BT
        if (!list.any { it.kind == "PEN" }) {
            val penStatus = try { Settings.Global.getInt(context.contentResolver, "lenovo_pen_status", 0) } catch (_: Exception) { 0 }
            if (penConnected || (penStatus == 1 && penBattery in 0..100)) {
                val pName = try { Settings.Global.getString(context.contentResolver, "pen_name") } catch (_: Exception) { null } ?: "Pen"
                list.add(AccessoryItem("pen_global", shortenName(pName, "PEN"), "PEN", penBattery, penCharging))
            }
        }

        AccessoryStore.save(context, list)
        onUpdated(list)
    }

    @SuppressLint("MissingPermission")
    private fun enqueueGattBatteryRead(device: BluetoothDevice) {
        val addr = device.address ?: return
        val now = System.currentTimeMillis()
        val last = gattLastTry[addr] ?: 0L
        if (now - last < 30_000L) return
        if (gattQueue.any { it.address == addr }) return
        gattLastTry[addr] = now
        gattQueue.addLast(device)
        drainGattQueue()
    }

    @SuppressLint("MissingPermission")
    private fun drainGattQueue() {
        if (gattBusy) return
        val next = gattQueue.removeFirstOrNull() ?: return
        gattBusy = true
        try {
            activeGatt?.close()
        } catch (_: Exception) {}
        try {
            activeGatt = next.connectGatt(context, false, object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        gatt.discoverServices()
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        finishGatt(gatt)
                    }
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    val ch = gatt.getService(svcBatteryUuid)?.getCharacteristic(charBatteryUuid)
                    if (status == BluetoothGatt.GATT_SUCCESS && ch != null) {
                        gatt.readCharacteristic(ch)
                    } else {
                        finishGatt(gatt)
                    }
                }

                @Suppress("DEPRECATION")
                override fun onCharacteristicRead(
                    gatt: BluetoothGatt,
                    characteristic: android.bluetooth.BluetoothGattCharacteristic,
                    status: Int
                ) {
                    if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == charBatteryUuid) {
                        val v = characteristic.value?.firstOrNull()?.toInt()?.and(0xFF) ?: -1
                        if (v in 0..100) {
                            btBatteries[gatt.device.address] = v
                            publish()
                        }
                    }
                    finishGatt(gatt)
                }

                override fun onCharacteristicRead(
                    gatt: BluetoothGatt,
                    characteristic: android.bluetooth.BluetoothGattCharacteristic,
                    value: ByteArray,
                    status: Int
                ) {
                    if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == charBatteryUuid) {
                        val v = value.firstOrNull()?.toInt()?.and(0xFF) ?: -1
                        if (v in 0..100) {
                            btBatteries[gatt.device.address] = v
                            publish()
                        }
                    }
                    finishGatt(gatt)
                }
            }, BluetoothDevice.TRANSPORT_LE)
        } catch (_: Exception) {
            gattBusy = false
            drainGattQueue()
        }
    }

    @SuppressLint("MissingPermission")
    private fun finishGatt(gatt: BluetoothGatt) {
        try { gatt.disconnect() } catch (_: Exception) {}
        try { gatt.close() } catch (_: Exception) {}
        if (activeGatt == gatt) activeGatt = null
        gattBusy = false
        drainGattQueue()
    }

    private fun isDeviceConnected(device: BluetoothDevice): Boolean {
        return try {
            val m = device.javaClass.getMethod("isConnected")
            (m.invoke(device) as? Boolean) == true
        } catch (_: Exception) {
            false
        }
    }

    private fun getReflectBatteryLevel(device: BluetoothDevice): Int {
        return try {
            val m = device.javaClass.getMethod("getBatteryLevel")
            (m.invoke(device) as? Int) ?: -1
        } catch (_: Exception) {
            -1
        }
    }

    @SuppressLint("MissingPermission")
    private fun classifyDevice(device: BluetoothDevice, lower: String): String {
        return when {
            lower.contains("pen") || lower.contains("stylus") -> "PEN"
            lower.contains("karnage") || lower.contains("mouse") -> "MOUSE"
            lower.contains("optimus") || lower.contains("keyboard") -> "KEYBOARD"
            lower.contains("buds") || lower.contains("enco") || lower.contains("airpod") || lower.contains("head") -> "BUDS"
            else -> {
                val major = try { device.bluetoothClass?.majorDeviceClass } catch (_: Exception) { null }
                val dc = try { device.bluetoothClass?.deviceClass } catch (_: Exception) { null }
                when {
                    major == BluetoothClass.Device.Major.AUDIO_VIDEO -> "BUDS"
                    dc == 0x0580 -> "MOUSE"
                    dc == 0x0540 -> "KEYBOARD"
                    else -> "OTHER"
                }
            }
        }
    }

    private fun shortenName(raw: String, kind: String): String {
        val l = raw.lowercase()
        return when {
            l.contains("karnage") -> "Karnage"
            l.contains("optimus") -> "Optimus"
            l.contains("enco") -> "Enco Buds"
            kind == "PEN" -> "Pen"
            raw.length > 10 -> raw.take(10)
            else -> raw
        }
    }
}
