package `in`.karnage.blink.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.karnage.blink.R
import `in`.karnage.blink.hid.T331Protocol
import `in`.karnage.blink.model.ConnectionKind
import `in`.karnage.blink.model.DeviceUiState
import `in`.karnage.blink.model.MouseProfile
import kotlin.math.roundToInt

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home),
    KEYS("Keys", Icons.Default.Mouse),
    DPI("DPI", Icons.Default.Speed),
    LIGHT("Light", Icons.Default.LightMode),
    INFO("Info", Icons.Default.Settings),
}

private val PRESET_COLORS = listOf(
    0xFFE5252AL, // Nothing Red
    0xFFFF3B30L, // Red
    0xFFFF9500L, // Orange
    0xFFFFD60AL, // Yellow
    0xFF34C759L, // Green
    0xFF00C7BEL, // Mint
    0xFF00FFFFL, // Cyan
    0xFF0A84FFL, // Blue
    0xFF5856D6L, // Indigo
    0xFFBF5AF2L, // Purple
    0xFFFF2D55L, // Pink
    0xFFFFFFFFL, // White
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    state: DeviceUiState,
    onScanUsb: () -> Unit,
    onReadBleBattery: () -> Unit,
    onPing: () -> Unit,
    onUpdateProfile: (MouseProfile, String) -> Unit,
    onRestoreFactory: () -> Unit,
    onTestDpiNotification: () -> Unit,
) {
    var selectedTab by remember { mutableStateOf(Tab.HOME) }
    val haptics = LocalHapticFeedback.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        val isTablet = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBg,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianBg),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(NothingRed))
                            Text("KARNAGE", fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 1.5.sp)
                            Text("BLINK", color = SubtleText, fontSize = 15.sp, letterSpacing = 1.2.sp)
                        }
                    },
                    actions = {
                        val dotColor = when (state.connectionKind) {
                            ConnectionKind.USB_WIRED, ConnectionKind.WIRELESS_24G -> SuccessGreen
                            ConnectionKind.BLUETOOTH_LE -> WarningAmber
                            ConnectionKind.DISCONNECTED -> Color.Gray
                        }
                        Surface(
                            color = CardSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, CardBorder),
                            modifier = Modifier.padding(end = 14.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                                val batText = if (state.batteryPercent >= 0) " • ${state.batteryPercent}%" else ""
                                Text("${state.connectionKind.label}$batText", fontSize = 12.sp, color = Color.White)
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!isTablet) {
                    NavigationBar(containerColor = Color(0xFF121212)) {
                        Tab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = selectedTab == tab,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedTab = tab
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = Color.White,
                                    indicatorColor = Color(0xFF2B2B2B),
                                    unselectedIconColor = SubtleText,
                                    unselectedTextColor = SubtleText,
                                )
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Row(modifier = Modifier.fillMaxSize().padding(padding)) {
                // Tablet LEFT-SIDE VERTICAL NAVIGATION RAIL
                if (isTablet) {
                    NavigationRail(
                        containerColor = Color(0xFF111111),
                        modifier = Modifier.fillMaxHeight().width(86.dp),
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        Tab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = selectedTab == tab,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedTab = tab
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(24.dp)) },
                                label = { Text(tab.label, fontSize = 11.sp) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = Color.White,
                                    indicatorColor = Color(0xFF2B2B2B),
                                    unselectedIconColor = SubtleText,
                                    unselectedTextColor = SubtleText,
                                ),
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    Box(modifier = Modifier.fillMaxHeight().width(1.dp).background(CardBorder))
                }

                // Main content area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = if (isTablet) 24.dp else 16.dp, vertical = 12.dp)
                ) {
                    when (selectedTab) {
                        Tab.HOME -> HomeTab(state, isTablet, onScanUsb, onReadBleBattery, onPing, onTestDpiNotification)
                        Tab.KEYS -> KeysTab(state.profile, isTablet, onUpdateProfile)
                        Tab.DPI -> DpiTab(state.profile, isTablet, onUpdateProfile)
                        Tab.LIGHT -> LightTab(state.profile, isTablet, onUpdateProfile)
                        Tab.INFO -> InfoTab(state, onScanUsb, onReadBleBattery, onPing, onRestoreFactory, onTestDpiNotification)
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CardSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CardBorder),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun MetricTile(title: String, value: String, subtitle: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = CardSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CardBorder),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontSize = 11.sp, color = SubtleText)
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, fontSize = 12.sp, color = SubtleText)
        }
    }
}

@Composable
private fun HomeTab(
    state: DeviceUiState,
    isTablet: Boolean,
    onScanUsb: () -> Unit,
    onReadBleBattery: () -> Unit,
    onPing: () -> Unit,
    onTestDpiNotification: () -> Unit,
) {
    val activeStage = state.profile.dpiStages.getOrNull(state.profile.activeDpiIndex) ?: state.profile.dpiStages.first()

    if (isTablet) {
        val isUsbConnected = state.connectionKind == ConnectionKind.USB_WIRED || state.connectionKind == ConnectionKind.WIRELESS_24G
        val batterySubtitle = when {
            state.isCharging -> "Charging"
            state.batteryPercent < 0 -> "Waiting"
            state.batteryPercent <= 20 -> "Low battery"
            state.batteryPercent <= 50 -> "Medium"
            else -> "Good"
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left column: Title, actions, and 2x2 metrics grid
            Column(
                modifier = Modifier.weight(0.46f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                GlassCard {
                    Text(
                        state.connectionKind.label.uppercase(),
                        fontSize = 11.sp,
                        color = if (isUsbConnected) SuccessGreen else NothingRed,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp,
                    )
                    Text("Karnage Blink", fontSize = 36.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Wireless gaming mouse companion",
                        fontSize = 14.sp,
                        color = SubtleText,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (isUsbConnected) {
                            OutlinedButton(
                                onClick = onScanUsb,
                                border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.6f)),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(SuccessGreen))
                                Spacer(Modifier.width(8.dp))
                                Text("Connected", color = SuccessGreen)
                            }
                        } else {
                            Button(onClick = onScanUsb, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("Connect Mouse")
                            }
                        }
                        OutlinedButton(onClick = onReadBleBattery, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Bluetooth Bat")
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MetricTile("ACTIVE DPI", "${activeStage.value}", "Stage ${activeStage.index} of ${state.profile.dpiCount}", Modifier.weight(1f))
                        MetricTile("BATTERY", if (state.batteryPercent >= 0) "${state.batteryPercent}%" else "--", batterySubtitle, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MetricTile("POLLING", "${state.profile.reportRateHz} Hz", "${"%.1f".format(1000.0 / state.profile.reportRateHz)} ms", Modifier.weight(1f))
                        MetricTile("LIGHTING", state.profile.lighting.effect, "Bright ${state.profile.lighting.brightness}%", Modifier.weight(1f))
                    }
                }
            }

            // Right column: Full-height hero mouse showcase filling the Home screen
            Surface(
                modifier = Modifier.weight(0.54f).fillMaxHeight(),
                color = CardSurface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, CardBorder),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight(0.84f)
                            .aspectRatio(1f)
                            .clip(CircleShape)
                            .border(1.dp, Color(0x22FFFFFF), CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxHeight(0.64f)
                            .aspectRatio(1f)
                            .clip(CircleShape)
                            .background(Color(state.profile.lighting.colorHex).copy(alpha = 0.08f))
                    )
                    Image(
                        painter = painterResource(id = R.drawable.mouse_blink),
                        contentDescription = "Karnage Blink Mouse",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    } else {
        val scroll = rememberScrollState()
        val isUsbConnected = state.connectionKind == ConnectionKind.USB_WIRED || state.connectionKind == ConnectionKind.WIRELESS_24G
        val batterySubtitle = when {
            state.isCharging -> "Charging"
            state.batteryPercent < 0 -> "Waiting"
            state.batteryPercent <= 20 -> "Low battery"
            state.batteryPercent <= 50 -> "Medium"
            else -> "Good"
        }
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Phone stacked layout with large clean hero mouse
            GlassCard {
                Text(
                    state.connectionKind.label.uppercase(),
                    fontSize = 11.sp,
                    color = if (isUsbConnected) SuccessGreen else NothingRed,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                )
                Text("Karnage Blink", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Box(
                    modifier = Modifier.fillMaxWidth().height(300.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(240.dp)
                            .clip(CircleShape)
                            .border(1.dp, Color(0x22FFFFFF), CircleShape)
                    )
                    Image(
                        painter = painterResource(id = R.drawable.mouse_blink),
                        contentDescription = "Karnage Blink Mouse",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isUsbConnected) {
                        OutlinedButton(
                            onClick = onScanUsb,
                            border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.6f)),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(SuccessGreen))
                            Spacer(Modifier.width(8.dp))
                            Text("Connected", color = SuccessGreen)
                        }
                    } else {
                        Button(onClick = onScanUsb, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Connect Mouse") }
                    }
                    OutlinedButton(onClick = onReadBleBattery, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Bluetooth Bat") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricTile("ACTIVE DPI", "${activeStage.value}", "Stage ${activeStage.index} of ${state.profile.dpiCount}", Modifier.weight(1f))
                MetricTile("BATTERY", if (state.batteryPercent >= 0) "${state.batteryPercent}%" else "--", batterySubtitle, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricTile("POLLING", "${state.profile.reportRateHz} Hz", "${"%.1f".format(1000.0 / state.profile.reportRateHz)} ms", Modifier.weight(1f))
                MetricTile("LIGHTING", state.profile.lighting.effect, "Bright ${state.profile.lighting.brightness}%", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun KeysTab(profile: MouseProfile, isTablet: Boolean, onUpdate: (MouseProfile, String) -> Unit) {
    val haptics = LocalHapticFeedback.current
    var selectedKeyIdx by remember { mutableIntStateOf(0) }
    val selectedKey = profile.keys.getOrNull(selectedKeyIdx) ?: profile.keys.first()
    val locked = selectedKey.id == 1 && profile.leftClickLocked

    val keyListContent: @Composable () -> Unit = {
        GlassCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("6 Hardware Buttons", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Lock L-Click", fontSize = 12.sp, color = SubtleText)
                    Switch(
                        checked = profile.leftClickLocked,
                        onCheckedChange = { onUpdate(profile.copy(leftClickLocked = it), "local") }
                    )
                }
            }
            profile.keys.forEachIndexed { idx, kb ->
                val isSel = idx == selectedKeyIdx
                Surface(
                    color = if (isSel) Color(0xFF282828) else Color(0xFF1D1D1D),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (isSel) Color.White else CardBorder),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedKeyIdx = idx
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(kb.label, fontWeight = FontWeight.SemiBold)
                        Text(kb.function, color = if (isSel) Color.White else SubtleText)
                    }
                }
            }
            OutlinedButton(
                onClick = { onUpdate(profile.copy(keys = MouseProfile.defaultKeys()), "keys") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text("Reset All Keys")
            }
        }
    }

    val pickerContent: @Composable () -> Unit = {
        GlassCard {
            Text("Assign ${selectedKey.label}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (locked) {
                Text("Unlock Left-Click to remap Key 1.", color = WarningAmber, fontSize = 13.sp)
            } else {
                // Big touch-friendly function pills (no tiny dropdowns!)
                val rows = T331Protocol.AVAILABLE_KEY_FUNCTIONS.chunked(3)
                rows.forEach { chunk ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        chunk.forEach { fn ->
                            val isActive = selectedKey.function == fn
                            FilterChip(
                                selected = isActive,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val newKeys = profile.keys.toMutableList()
                                    newKeys[selectedKeyIdx] = selectedKey.copy(function = fn)
                                    onUpdate(profile.copy(keys = newKeys), "keys")
                                },
                                label = { Text(fn, maxLines = 1, fontSize = 12.sp) },
                                modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                            )
                        }
                        repeat(3 - chunk.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }

    if (isTablet) {
        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(modifier = Modifier.weight(0.45f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                keyListContent()
            }
            Column(modifier = Modifier.weight(0.55f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                pickerContent()
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            keyListContent()
            pickerContent()
        }
    }
}

@Composable
private fun DpiTab(profile: MouseProfile, isTablet: Boolean, onUpdate: (MouseProfile, String) -> Unit) {
    val haptics = LocalHapticFeedback.current
    var pickerStageIdx by remember { mutableStateOf<Int?>(null) }

    pickerStageIdx?.let { idx ->
        val stage = profile.dpiStages[idx]
        ColorPickerDialog(
            initialColorHex = stage.colorHex,
            title = "DPI ${stage.index} Flash Color",
            onDismiss = { pickerStageIdx = null },
            onApply = { hex ->
                val stages = profile.dpiStages.toMutableList()
                stages[idx] = stage.copy(colorHex = hex)
                onUpdate(profile.copy(dpiStages = stages), "dpi_colors")
                pickerStageIdx = null
            }
        )
    }

    val stagesCard: @Composable () -> Unit = {
        GlassCard {
            Text("DPI Count (1–6)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..6).forEach { count ->
                    FilterChip(
                        selected = profile.dpiCount == count,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val newActive = profile.activeDpiIndex.coerceAtMost(count - 1)
                            onUpdate(profile.copy(dpiCount = count, activeDpiIndex = newActive), "dpi")
                        },
                        label = { Text("$count") },
                        modifier = Modifier.heightIn(min = 46.dp),
                    )
                }
            }
        }
        GlassCard {
            Text("DPI Stages & Flash Colors", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            for (i in 0 until profile.dpiCount) {
                val stage = profile.dpiStages[i]
                val selected = i == profile.activeDpiIndex
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUpdate(profile.copy(activeDpiIndex = i), "dpi")
                                },
                                label = { Text("DPI ${stage.index}") },
                            )
                            Text("${stage.value}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Custom color picker button showing current stage color
                            OutlinedButton(
                                onClick = { pickerStageIdx = i },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 34.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(stage.colorHex))
                                        .border(1.dp, Color.White, CircleShape)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Custom", fontSize = 11.sp)
                            }
                            PRESET_COLORS.forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (stage.colorHex == hex) 2.5.dp else 1.dp,
                                            color = if (stage.colorHex == hex) Color.White else CardBorder,
                                            shape = CircleShape,
                                        )
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val stages = profile.dpiStages.toMutableList()
                                            stages[i] = stage.copy(colorHex = hex)
                                            onUpdate(profile.copy(dpiStages = stages), "dpi_colors")
                                        }
                                )
                            }
                        }
                    }
                    Slider(
                        value = stage.value.toFloat(),
                        onValueChange = { newVal ->
                            val snapped = ((newVal / 50f).roundToInt() * 50).coerceIn(50, 24000)
                            val stages = profile.dpiStages.toMutableList()
                            stages[i] = stage.copy(value = snapped)
                            onUpdate(profile.copy(dpiStages = stages), "dpi")
                        },
                        valueRange = 50f..24000f,
                    )
                }
            }
        }
    }

    val tuningCard: @Composable () -> Unit = {
        GlassCard {
            Text("Report Rate", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(125, 250, 500, 1000).forEach { hz ->
                    FilterChip(
                        selected = profile.reportRateHz == hz,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdate(profile.copy(reportRateHz = hz), "rate")
                        },
                        label = { Text("${hz}Hz") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }
        GlassCard {
            Text("Sleep Settings", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 5, 6, 10, 15, 20, 30).forEach { min ->
                    FilterChip(
                        selected = profile.sleepMinutes == min,
                        onClick = { onUpdate(profile.copy(sleepMinutes = min), "sleep") },
                        label = { Text("${min}m") },
                        modifier = Modifier.heightIn(min = 46.dp),
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Move to wake up")
                Switch(
                    checked = profile.moveToWake,
                    onCheckedChange = { onUpdate(profile.copy(moveToWake = it), "sleep") }
                )
            }
        }
    }

    if (isTablet) {
        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(modifier = Modifier.weight(0.6f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                stagesCard()
            }
            Column(modifier = Modifier.weight(0.4f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                tuningCard()
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            stagesCard()
            tuningCard()
        }
    }
}

@Composable
private fun LightTab(profile: MouseProfile, isTablet: Boolean, onUpdate: (MouseProfile, String) -> Unit) {
    val l = profile.lighting
    val haptics = LocalHapticFeedback.current
    var showColorPicker by remember { mutableStateOf(false) }

    if (showColorPicker) {
        ColorPickerDialog(
            initialColorHex = l.colorHex,
            title = "Lighting Color",
            onDismiss = { showColorPicker = false },
            onApply = { hex ->
                onUpdate(profile.copy(lighting = l.copy(colorHex = hex)), "light")
                showColorPicker = false
            }
        )
    }

    val controls: @Composable () -> Unit = {
        GlassCard {
            Text("Lighting Effect", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Breathing", "Static", "Neon", "Off").forEach { eff ->
                    FilterChip(
                        selected = l.effect == eff,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdate(profile.copy(lighting = l.copy(effect = eff)), "light")
                        },
                        label = { Text(eff) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }
        GlassCard {
            Text("Brightness (${l.brightness}%)", fontSize = 14.sp)
            Slider(
                value = l.brightness.toFloat(),
                onValueChange = { onUpdate(profile.copy(lighting = l.copy(brightness = it.roundToInt())), "light") },
                valueRange = 0f..100f,
            )
            Text("Speed (${l.speed}%)", fontSize = 14.sp)
            Slider(
                value = l.speed.toFloat(),
                onValueChange = { onUpdate(profile.copy(lighting = l.copy(speed = it.roundToInt())), "light") },
                valueRange = 0f..100f,
            )
        }
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Color", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                OutlinedButton(
                    onClick = { showColorPicker = true },
                    modifier = Modifier.heightIn(min = 40.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Color(l.colorHex))
                            .border(1.dp, Color.White, CircleShape)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Color Picker", fontSize = 12.sp)
                }
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PRESET_COLORS.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (l.colorHex == hex) 3.dp else 1.dp,
                                color = if (l.colorHex == hex) Color.White else CardBorder,
                                shape = CircleShape,
                            )
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdate(profile.copy(lighting = l.copy(colorHex = hex)), "light")
                            }
                    )
                }
            }
        }
    }

    val preview: @Composable () -> Unit = {
        GlassCard {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Live Preview", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Box(modifier = Modifier.size(230.dp), contentAlignment = Alignment.Center) {
                    val alpha = if (l.effect == "Off") 0f else (l.brightness / 100f) * 0.45f
                    Box(
                        modifier = Modifier
                            .size(185.dp)
                            .clip(CircleShape)
                            .background(Color(l.colorHex).copy(alpha = alpha))
                    )
                    Image(
                        painter = painterResource(id = R.drawable.mouse_blink),
                        contentDescription = "Mouse Preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(200.dp),
                    )
                }
                Text("${l.effect} • ${l.brightness}% brightness", color = SubtleText, fontSize = 13.sp)
            }
        }
    }

    if (isTablet) {
        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(modifier = Modifier.weight(0.55f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                controls()
            }
            Column(modifier = Modifier.weight(0.45f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                preview()
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            controls()
            preview()
        }
    }
}

@Composable
private fun InfoTab(
    state: DeviceUiState,
    onScanUsb: () -> Unit,
    onReadBleBattery: () -> Unit,
    onPing: () -> Unit,
    onRestoreFactory: () -> Unit,
    onTestDpiNotification: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GlassCard {
            Text("Device Info", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text("Model: Karnage Blink", fontSize = 13.sp, color = SubtleText)
            Text("App Version: v1.1.0", fontSize = 13.sp, color = SubtleText)
            Text("Firmware: ${state.firmwareText}", fontSize = 13.sp, color = SubtleText)
            Text("Status: ${state.lastActivity}", fontSize = 13.sp)
        }
        GlassCard {
            Text("Actions & Widgets", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text("Long-press your home screen → Widgets → Mini Battery (1×1), DPI Pill (1×1), Karnage Battery (2×1), or Karnage Controls (4×1).", fontSize = 12.sp, color = SubtleText)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onScanUsb, modifier = Modifier.heightIn(min = 48.dp)) { Text("Reconnect") }
                OutlinedButton(onClick = onReadBleBattery, modifier = Modifier.heightIn(min = 48.dp)) { Text("Bluetooth Battery") }
                OutlinedButton(onClick = onPing, modifier = Modifier.heightIn(min = 48.dp)) { Text("Refresh Info") }
                OutlinedButton(onClick = onTestDpiNotification, modifier = Modifier.heightIn(min = 48.dp)) { Text("Test DPI Alert") }
            }
            OutlinedButton(onClick = onRestoreFactory, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Restore Factory Settings", color = NothingRed)
            }
        }
    }
}
