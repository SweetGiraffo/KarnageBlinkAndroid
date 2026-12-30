package `in`.karnage.blink.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlin.math.roundToInt

private val PICKER_PRESETS = listOf(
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

@Composable
fun ColorPickerDialog(
    initialColorHex: Long,
    title: String = "Choose Color",
    onDismiss: () -> Unit,
    onApply: (Long) -> Unit,
) {
    val initHsv = remember(initialColorHex) {
        FloatArray(3).also { AndroidColor.colorToHSV(initialColorHex.toInt(), it) }
    }
    var hue by remember(initialColorHex) { mutableFloatStateOf(initHsv[0]) }
    var sat by remember(initialColorHex) { mutableFloatStateOf(initHsv[1]) }
    var value by remember(initialColorHex) { mutableFloatStateOf(initHsv[2]) }

    val currentInt = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))
    val currentHexLong = (0xFF000000L or (currentInt.toLong() and 0x00FFFFFFL))
    val currentColor = Color(currentHexLong)
    val r = AndroidColor.red(currentInt)
    val g = AndroidColor.green(currentInt)
    val b = AndroidColor.blue(currentInt)

    fun setFromRgb(newR: Int, newG: Int, newB: Int) {
        val hsv = FloatArray(3)
        AndroidColor.RGBToHSV(newR.coerceIn(0, 255), newG.coerceIn(0, 255), newB.coerceIn(0, 255), hsv)
        hue = hsv[0]
        sat = hsv[1]
        value = hsv[2]
    }

    fun setFromHex(hex: Long) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(hex.toInt(), hsv)
        hue = hsv[0]
        sat = hsv[1]
        value = hsv[2]
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = Color(0xFF171717),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(currentColor)
                                .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        )
                        Text(
                            "#%06X".format(currentInt and 0xFFFFFF),
                            fontSize = 13.sp,
                            color = SubtleText,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                // 2D HSV Saturation / Value square + vertical Hue bar
                Row(
                    modifier = Modifier.fillMaxWidth().height(190.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val pureHueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    sat = (offset.x / size.width).coerceIn(0f, 1f)
                                    value = 1f - (offset.y / size.height).coerceIn(0f, 1f)
                                }
                            }
                            .pointerInput(Unit) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    sat = (change.position.x / size.width).coerceIn(0f, 1f)
                                    value = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawRect(brush = Brush.horizontalGradient(listOf(Color.White, pureHueColor)))
                            drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                            val cx = sat * size.width
                            val cy = (1f - value) * size.height
                            drawCircle(color = Color.Black, radius = 9.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 3.dp.toPx()))
                            drawCircle(color = Color.White, radius = 9.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 2.dp.toPx()))
                        }
                    }

                    // Hue rainbow bar
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    hue = ((offset.y / size.height).coerceIn(0f, 1f)) * 360f
                                }
                            }
                            .pointerInput(Unit) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    hue = ((change.position.y / size.height).coerceIn(0f, 1f)) * 360f
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val hueColors = (0..6).map { i ->
                                Color(AndroidColor.HSVToColor(floatArrayOf(i * 60f, 1f, 1f)))
                            }
                            drawRect(brush = Brush.verticalGradient(hueColors))
                            val y = (hue / 360f) * size.height
                            drawLine(
                                color = Color.White,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 3.dp.toPx(),
                            )
                        }
                    }
                }

                // RGB fine-tuning sliders
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    RgbSliderRow("R", r, Color(0xFFFF453A)) { setFromRgb(it, g, b) }
                    RgbSliderRow("G", g, Color(0xFF32D74B)) { setFromRgb(r, it, b) }
                    RgbSliderRow("B", b, Color(0xFF0A84FF)) { setFromRgb(r, g, it) }
                }

                // Quick preset swatches
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PICKER_PRESETS.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (currentHexLong == hex) 2.5.dp else 1.dp,
                                    color = if (currentHexLong == hex) Color.White else CardBorder,
                                    shape = CircleShape,
                                )
                                .clickable { setFromHex(hex) }
                        )
                    }
                }

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel", color = SubtleText) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onApply(currentHexLong) },
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Text("Apply Color")
                    }
                }
            }
        }
    }
}

@Composable
private fun RgbSliderRow(label: String, value: Int, tint: Color, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tint, modifier = Modifier.width(18.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint),
            modifier = Modifier.weight(1f).height(28.dp),
        )
        Text("$value", fontSize = 12.sp, color = SubtleText, modifier = Modifier.width(30.dp))
    }
}
