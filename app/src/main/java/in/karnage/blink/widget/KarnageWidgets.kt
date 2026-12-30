package `in`.karnage.blink.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.*
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import `in`.karnage.blink.MainActivity
import `in`.karnage.blink.hid.AccessoryItem
import `in`.karnage.blink.hid.AccessoryStore
import `in`.karnage.blink.model.WidgetStateStore

// Translucent glassy Nothing-style surfaces
private val WidgetBgGlass = Color(0x99121212)   // ~60% opaque obsidian
private val WidgetCardGlass = Color(0x55282828) // ~33% opaque tile
private val WidgetRed = Color(0xFFE5252A)
private val WidgetGreen = Color(0xFF34C759)
private val WidgetAmber = Color(0xFFFFBF00)
private val WidgetMuted = Color(0xCCBDBDBD)

private object WidgetKeys {
    val MODE = stringPreferencesKey("mode")
    val CONNECTED = booleanPreferencesKey("connected")
    val BATTERY = intPreferencesKey("battery")
    val CHARGING = booleanPreferencesKey("charging")
    val DPI = intPreferencesKey("dpi")
    val STAGE = intPreferencesKey("stage")
    val COUNT = intPreferencesKey("count")
    val RATE = intPreferencesKey("rate")
    val LIGHT = stringPreferencesKey("light")
    val UPDATED_AT = longPreferencesKey("updated_at")
    val ACCESSORIES_JSON = stringPreferencesKey("accessories_json")
}

class BatteryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BatteryGlanceWidget()
}

class ControlWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ControlGlanceWidget()
}

class MiniBatteryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MiniBatteryGlanceWidget()
}

class DpiWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DpiGlanceWidget()
}

class AccessoriesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AccessoriesGlanceWidget()
}

object KarnageWidgetUpdater {
    private suspend fun pushState(
        context: Context,
        widget: GlanceAppWidget,
        snap: `in`.karnage.blink.model.SnapshotState,
        accessoriesJson: String,
        now: Long,
    ) {
        val manager = GlanceAppWidgetManager(context)
        for (id in manager.getGlanceIds(widget::class.java)) {
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, id) { prefs ->
                prefs.toMutablePreferences().apply {
                    this[WidgetKeys.MODE] = snap.modeLabel
                    this[WidgetKeys.CONNECTED] = snap.connected
                    this[WidgetKeys.BATTERY] = snap.batteryPercent
                    this[WidgetKeys.CHARGING] = snap.isCharging
                    this[WidgetKeys.DPI] = snap.activeDpi
                    this[WidgetKeys.STAGE] = snap.activeStage
                    this[WidgetKeys.COUNT] = snap.dpiCount
                    this[WidgetKeys.RATE] = snap.reportRateHz
                    this[WidgetKeys.LIGHT] = snap.lightingEffect
                    this[WidgetKeys.ACCESSORIES_JSON] = accessoriesJson
                    this[WidgetKeys.UPDATED_AT] = now
                }
            }
            widget.update(context, id)
        }
    }

    suspend fun updateAllWidgets(context: Context) {
        val snap = WidgetStateStore.load(context)
        val accessoriesJson = context.getSharedPreferences("karnage_accessories", Context.MODE_PRIVATE)
            .getString("items_json", "[]") ?: "[]"
        val now = System.currentTimeMillis()
        try {
            pushState(context, BatteryGlanceWidget(), snap, accessoriesJson, now)
            pushState(context, ControlGlanceWidget(), snap, accessoriesJson, now)
            pushState(context, MiniBatteryGlanceWidget(), snap, accessoriesJson, now)
            pushState(context, DpiGlanceWidget(), snap, accessoriesJson, now)
            pushState(context, AccessoriesGlanceWidget(), snap, accessoriesJson, now)
        } catch (_: Exception) {
        }
    }
}

/** Compact translucent 2x1 pill widget showing Battery + Active DPI */
class BatteryGlanceWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val fallback = WidgetStateStore.load(context)

        provideContent {
            val prefs = currentState<androidx.datastore.preferences.core.Preferences>()
            val connected = prefs[WidgetKeys.CONNECTED] ?: fallback.connected
            val battery = prefs[WidgetKeys.BATTERY] ?: fallback.batteryPercent
            val charging = prefs[WidgetKeys.CHARGING] ?: fallback.isCharging
            val dpi = prefs[WidgetKeys.DPI] ?: fallback.activeDpi
            val stage = prefs[WidgetKeys.STAGE] ?: fallback.activeStage
            val count = prefs[WidgetKeys.COUNT] ?: fallback.dpiCount

            val accent = when {
                !connected || battery < 0 -> Color(0xFF888888)
                battery <= 20 -> WidgetRed
                battery <= 50 -> WidgetAmber
                else -> WidgetGreen
            }
            val batText = if (battery >= 0) "$battery%" else "--"
            val batSub = if (charging) "Charging" else "Battery"

            Row(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(WidgetBgGlass)
                    .cornerRadius(16.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clickable(actionStartActivity<MainActivity>()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = GlanceModifier
                        .size(8.dp)
                        .cornerRadius(4.dp)
                        .background(accent)
                ) {}
                Spacer(modifier = GlanceModifier.width(8.dp))
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = batText,
                        style = TextStyle(color = ColorProvider(Color.White), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = batSub,
                        style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 10.sp)
                    )
                }
                Spacer(modifier = GlanceModifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "$dpi",
                        style = TextStyle(color = ColorProvider(Color.White), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "DPI $stage/$count",
                        style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 10.sp)
                    )
                }
            }
        }
    }

    private fun parseAccessoriesJson(raw: String?): List<AccessoryItem>? {
        if (raw.isNullOrBlank()) return null
        return try {
            val arr = org.json.JSONArray(raw)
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
            null
        }
    }
}

/** Compact translucent 3x1 / 4x1 dashboard widget showing Battery, Active DPI, Polling & Lighting */
class ControlGlanceWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val fallback = WidgetStateStore.load(context)

        provideContent {
            val prefs = currentState<androidx.datastore.preferences.core.Preferences>()
            val mode = prefs[WidgetKeys.MODE] ?: fallback.modeLabel
            val connected = prefs[WidgetKeys.CONNECTED] ?: fallback.connected
            val battery = prefs[WidgetKeys.BATTERY] ?: fallback.batteryPercent
            val dpi = prefs[WidgetKeys.DPI] ?: fallback.activeDpi
            val stage = prefs[WidgetKeys.STAGE] ?: fallback.activeStage
            val count = prefs[WidgetKeys.COUNT] ?: fallback.dpiCount
            val rate = prefs[WidgetKeys.RATE] ?: fallback.reportRateHz
            val light = prefs[WidgetKeys.LIGHT] ?: fallback.lightingEffect

            val batText = if (battery >= 0) "$battery%" else "--"
            val statusColor = if (connected) WidgetGreen else WidgetRed

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(WidgetBgGlass)
                    .cornerRadius(16.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clickable(actionStartActivity<MainActivity>()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = GlanceModifier
                            .size(6.dp)
                            .cornerRadius(3.dp)
                            .background(WidgetRed)
                    ) {}
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Text(
                        text = "KARNAGE BLINK",
                        style = TextStyle(color = ColorProvider(Color.White), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    Text(
                        text = mode,
                        style = TextStyle(color = ColorProvider(statusColor), fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    )
                }

                Spacer(modifier = GlanceModifier.height(6.dp))

                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .background(WidgetCardGlass)
                            .cornerRadius(10.dp)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(text = "BATTERY", style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 9.sp))
                        Text(text = batText, style = TextStyle(color = ColorProvider(Color.White), fontSize = 15.sp, fontWeight = FontWeight.Bold))
                    }
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .background(WidgetCardGlass)
                            .cornerRadius(10.dp)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(text = "DPI $stage/$count", style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 9.sp))
                        Text(text = "$dpi", style = TextStyle(color = ColorProvider(Color.White), fontSize = 15.sp, fontWeight = FontWeight.Bold))
                    }
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .background(WidgetCardGlass)
                            .cornerRadius(10.dp)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(text = "POLLING", style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 9.sp))
                        Text(text = "${rate}Hz", style = TextStyle(color = ColorProvider(Color.White), fontSize = 14.sp, fontWeight = FontWeight.Bold))
                    }
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .background(WidgetCardGlass)
                            .cornerRadius(10.dp)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(text = "LIGHT", style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 9.sp))
                        Text(text = light, style = TextStyle(color = ColorProvider(Color.White), fontSize = 13.sp, fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
    }
}

/** Tiny 1x1 translucent battery badge widget */
class MiniBatteryGlanceWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val fallback = WidgetStateStore.load(context)

        provideContent {
            val prefs = currentState<androidx.datastore.preferences.core.Preferences>()
            val connected = prefs[WidgetKeys.CONNECTED] ?: fallback.connected
            val battery = prefs[WidgetKeys.BATTERY] ?: fallback.batteryPercent
            val accent = when {
                !connected || battery < 0 -> Color(0xFF888888)
                battery <= 20 -> WidgetRed
                battery <= 50 -> WidgetAmber
                else -> WidgetGreen
            }
            val batText = if (battery >= 0) "$battery%" else "--"

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(WidgetBgGlass)
                    .cornerRadius(16.dp)
                    .padding(6.dp)
                    .clickable(actionStartActivity<MainActivity>()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = GlanceModifier
                        .size(8.dp)
                        .cornerRadius(4.dp)
                        .background(accent)
                ) {}
                Spacer(modifier = GlanceModifier.height(4.dp))
                Text(
                    text = batText,
                    style = TextStyle(color = ColorProvider(Color.White), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "BAT",
                    style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 9.sp)
                )
            }
        }
    }
}

/** Tiny 1x1 translucent active DPI badge widget */
class DpiGlanceWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val fallback = WidgetStateStore.load(context)

        provideContent {
            val prefs = currentState<androidx.datastore.preferences.core.Preferences>()
            val dpi = prefs[WidgetKeys.DPI] ?: fallback.activeDpi
            val stage = prefs[WidgetKeys.STAGE] ?: fallback.activeStage
            val count = prefs[WidgetKeys.COUNT] ?: fallback.dpiCount

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(WidgetBgGlass)
                    .cornerRadius(16.dp)
                    .padding(6.dp)
                    .clickable(actionStartActivity<MainActivity>()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$dpi",
                    style = TextStyle(color = ColorProvider(Color.White), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = "DPI $stage/$count",
                    style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 9.sp)
                )
            }
        }
    }
}

/** Dynamic 4x1 translucent multi-device battery widget (Tablet, Pen, Mouse, Keyboard, Buds) */
class AccessoriesGlanceWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val fallback = AccessoryStore.load(context)

        provideContent {
            val raw = currentState<androidx.datastore.preferences.core.Preferences>()[WidgetKeys.ACCESSORIES_JSON]
            val items = (parseAccessoriesJson(raw) ?: fallback).ifEmpty {
                listOf(AccessoryItem("tablet", "Tablet", "TABLET", -1, false))
            }
            val shown = items.take(5)

            Row(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(WidgetBgGlass)
                    .cornerRadius(16.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .clickable(actionStartActivity<MainActivity>()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                shown.forEachIndexed { idx, item ->
                    if (idx > 0) {
                        Spacer(modifier = GlanceModifier.width(6.dp))
                    }
                    val accent = when {
                        item.batteryPercent < 0 -> Color(0xFF888888)
                        item.batteryPercent <= 20 -> WidgetRed
                        item.batteryPercent <= 50 -> WidgetAmber
                        else -> WidgetGreen
                    }
                    val batText = when {
                        item.batteryPercent >= 0 && item.isCharging -> "${item.batteryPercent}%⚡"
                        item.batteryPercent >= 0 -> "${item.batteryPercent}%"
                        else -> "--"
                    }
                    val tag = when (item.kind) {
                        "TABLET" -> "TAB"
                        "PEN" -> "PEN"
                        "MOUSE" -> "MOUSE"
                        "KEYBOARD" -> "KB"
                        "BUDS" -> "BUDS"
                        else -> "BT"
                    }

                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .fillMaxHeight()
                            .background(WidgetCardGlass)
                            .cornerRadius(12.dp)
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = GlanceModifier
                                    .size(6.dp)
                                    .cornerRadius(3.dp)
                                    .background(accent)
                            ) {}
                            Spacer(modifier = GlanceModifier.width(4.dp))
                            Text(
                                text = tag,
                                style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 9.sp, fontWeight = FontWeight.Medium)
                            )
                        }
                        Spacer(modifier = GlanceModifier.height(2.dp))
                        Text(
                            text = batText,
                            style = TextStyle(color = ColorProvider(Color.White), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = item.name,
                            maxLines = 1,
                            style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 9.sp)
                        )
                    }
                }
            }
        }
    }

    private fun parseAccessoriesJson(raw: String?): List<AccessoryItem>? {
        if (raw.isNullOrBlank()) return null
        return try {
            val arr = org.json.JSONArray(raw)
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
            null
        }
    }
}
