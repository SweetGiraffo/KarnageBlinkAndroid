package `in`.karnage.blink.model

import android.content.Context

data class SnapshotState(
    val modeLabel: String,
    val connected: Boolean,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val activeDpi: Int,
    val activeStage: Int,
    val dpiCount: Int,
    val reportRateHz: Int,
    val lightingEffect: String,
)

object WidgetStateStore {
    private const val PREFS = "karnage_widget_state"

    fun save(context: Context, state: DeviceUiState) {
        val activeIdx = state.profile.activeDpiIndex.coerceIn(0, state.profile.dpiStages.lastIndex)
        val stage = state.profile.dpiStages[activeIdx]
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("mode", state.connectionKind.label)
            .putBoolean("connected", state.connectionKind != ConnectionKind.DISCONNECTED)
            .putInt("battery", state.batteryPercent)
            .putBoolean("charging", state.isCharging)
            .putInt("dpi", stage.value)
            .putInt("stage", stage.index)
            .putInt("count", state.profile.dpiCount)
            .putInt("rate", state.profile.reportRateHz)
            .putString("light", state.profile.lighting.effect)
            .apply()
    }

    fun load(context: Context): SnapshotState {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return SnapshotState(
            modeLabel = p.getString("mode", "Not Connected") ?: "Not Connected",
            connected = p.getBoolean("connected", false),
            batteryPercent = p.getInt("battery", -1),
            isCharging = p.getBoolean("charging", false),
            activeDpi = p.getInt("dpi", 1600),
            activeStage = p.getInt("stage", 2),
            dpiCount = p.getInt("count", 6),
            reportRateHz = p.getInt("rate", 1000),
            lightingEffect = p.getString("light", "Breathing") ?: "Breathing",
        )
    }
}
