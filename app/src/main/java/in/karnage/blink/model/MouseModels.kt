package `in`.karnage.blink.model

enum class ConnectionKind(val label: String) {
    DISCONNECTED("Not Connected"),
    BLUETOOTH_LE("Bluetooth Mode"),
    USB_WIRED("USB Mode"),
    WIRELESS_24G("2.4GHz Mode"),
}

data class DpiStage(
    val index: Int,
    val value: Int,
    val colorHex: Long,
)

data class KeyBinding(
    val id: Int,
    val label: String,
    val function: String,
)

data class LightingSettings(
    val effect: String = "Breathing", // Breathing, Static, Neon, Off
    val brightness: Int = 75,         // 0..100
    val speed: Int = 50,              // 0..100
    val colorHex: Long = 0xFFE5252A,
)

data class MouseProfile(
    val activeDpiIndex: Int = 1,
    val dpiCount: Int = 6,
    val reportRateHz: Int = 1000,
    val sleepMinutes: Int = 6,
    val moveToWake: Boolean = true,
    val leftClickLocked: Boolean = true,
    val dpiStages: List<DpiStage> = defaultDpiStages(),
    val keys: List<KeyBinding> = defaultKeys(),
    val lighting: LightingSettings = LightingSettings(),
) {
    companion object {
        fun defaultDpiStages() = listOf(
            DpiStage(1, 800, 0xFFFF3B30),
            DpiStage(2, 1600, 0xFF34C759),
            DpiStage(3, 2400, 0xFF0A84FF),
            DpiStage(4, 3200, 0xFFBF5AF2),
            DpiStage(5, 5600, 0xFFFFD60A),
            DpiStage(6, 12000, 0xFF64D2FF),
        )

        fun defaultKeys() = listOf(
            KeyBinding(1, "Key 1", "Left-Click"),
            KeyBinding(2, "Key 2", "Right-Click"),
            KeyBinding(3, "Key 3", "Middle-Click"),
            KeyBinding(4, "Key 4", "Forward"),
            KeyBinding(5, "Key 5", "Backward"),
            KeyBinding(6, "Key 6", "DPI Loop"),
        )
    }
}

data class DeviceUiState(
    val connectionKind: ConnectionKind = ConnectionKind.DISCONNECTED,
    val batteryPercent: Int = -1,
    val isCharging: Boolean = false,
    val firmwareText: String = "—",
    val lastActivity: String = "Plug in USB/2.4G dongle via OTG or tap Read BLE Battery.",
    val profile: MouseProfile = MouseProfile(),
)
