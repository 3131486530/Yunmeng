package com.Yunmeng.love.feature.editor

import android.graphics.Color as AndroidColor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

import com.Yunmeng.love.R

import java.util.Locale

/** 预设色块：名称、色值与是否当前选中。 */
data class EditorColorSwatch(
    val label: String,
    val argb: Int,
    val selected: Boolean,
)

/** 色相条用的七段彩虹，0° 与 360° 都是红，首尾相接看不出断点。 */
private val HUE_STOPS = listOf(0f, 60f, 120f, 180f, 240f, 300f, 360f)
    .map { degree -> Color(AndroidColor.HSVToColor(floatArrayOf(degree, 1f, 1f))) }

/**
 * 颜色自定义面板：预设色点选 + 色相、饱和度、明度三档微调。
 *
 * 面板直接作为排版底部面板的内容替换显示，不再套一层弹窗，
 * 符合全站「弹窗统一走底部面板」的形态要求。
 */
@Composable
fun EditorColorPanel(
    swatches: List<EditorColorSwatch>,
    argb: Int,
    onPickSwatch: (EditorColorSwatch) -> Unit,
    onApplyCustom: (Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 打开面板时按当前色值初始化一次，之后只跟随本面板内的拖动，
    // 避免用户拖滑块时偏好回流把滑块吸回原值。
    val initialHsv = remember { FloatArray(3).also { AndroidColor.colorToHSV(argb, it) } }
    var hue by remember { mutableStateOf(initialHsv[0]) }
    var saturation by remember { mutableStateOf(initialHsv[1]) }
    var brightness by remember { mutableStateOf(initialHsv[2]) }
    var previewArgb by remember { mutableStateOf(argb) }

    fun syncFromArgb(next: Int) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(next, hsv)
        hue = hsv[0]
        saturation = hsv[1]
        brightness = hsv[2]
        previewArgb = next
    }

    fun applyFromSliders() {
        val next = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness))
        previewArgb = next
        onApplyCustom(next)
    }

    Column(modifier = modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .height(72.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(previewArgb)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.editor_color_preview),
                style = MaterialTheme.typography.titleMedium,
                color = contentColorOn(previewArgb),
            )
        }
        Text(
            text = hexArgbOf(previewArgb),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 6.dp),
        )

        ColorSectionLabel(stringResource(R.string.editor_color_sec_preset))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            swatches.forEach { swatch ->
                ColorSwatchDot(
                    swatch = swatch,
                    onClick = {
                        syncFromArgb(swatch.argb)
                        onPickSwatch(swatch)
                    },
                )
            }
        }

        ColorSectionLabel(stringResource(R.string.editor_color_sec_custom))
        // 支持直接输入 ARGB 十六进制：六位按不透明处理，八位按 AARRGGBB 处理。
        var hexText by remember { mutableStateOf(hexArgbOf(argb)) }
        val parsedArgb = parseArgbText(hexText)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = hexText,
                onValueChange = { raw ->
                    val cleaned = raw.uppercase(Locale.US)
                        .filter { it.isDigit() || it in 'A'..'F' || it == '#' }
                        .take(9)
                    hexText = cleaned
                    // 输入合法即时刷新预览与滑块，真正落库等用户点「应用」，
                    // 避免逐字符输入时反复写偏好。
                    parseArgbText(cleaned)?.let { syncFromArgb(it) }
                },
                singleLine = true,
                isError = parsedArgb == null,
                label = { Text(stringResource(R.string.editor_color_hex_label)) },
                supportingText = { Text(stringResource(R.string.editor_color_hex_hint)) },
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                enabled = parsedArgb != null,
                onClick = {
                    parsedArgb?.let { next ->
                        syncFromArgb(next)
                        onApplyCustom(next)
                    }
                },
            ) {
                Text(stringResource(R.string.editor_color_apply))
            }
        }
        ColorSliderRow(
            label = stringResource(R.string.editor_color_hue),
            value = hue,
            valueRange = 0f..360f,
            gradient = HUE_STOPS,
            onValueChange = { hue = it },
            onValueChangeFinished = { applyFromSliders() },
        )
        val saturationStops = listOf(
            AndroidColor.HSVToColor(floatArrayOf(hue, 0f, brightness)),
            AndroidColor.HSVToColor(floatArrayOf(hue, 1f, brightness)),
        ).map { Color(it) }
        ColorSliderRow(
            label = stringResource(R.string.editor_color_saturation),
            value = saturation,
            valueRange = 0f..1f,
            gradient = saturationStops,
            onValueChange = { saturation = it },
            onValueChangeFinished = { applyFromSliders() },
        )
        val brightnessStops = listOf(
            AndroidColor.HSVToColor(floatArrayOf(hue, saturation, 0f)),
            AndroidColor.HSVToColor(floatArrayOf(hue, saturation, 1f)),
        ).map { Color(it) }
        ColorSliderRow(
            label = stringResource(R.string.editor_color_brightness),
            value = brightness,
            valueRange = 0f..1f,
            gradient = brightnessStops,
            onValueChange = { brightness = it },
            onValueChangeFinished = { applyFromSliders() },
        )

        TextButton(onClick = onBack, modifier = Modifier.padding(start = 8.dp, top = 4.dp)) {
            Text(stringResource(R.string.editor_color_back))
        }
    }
}

@Composable
private fun ColorSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp),
    )
}

@Composable
private fun ColorSwatchDot(
    swatch: EditorColorSwatch,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color(swatch.argb))
                .border(
                    width = if (swatch.selected) 3.dp else 1.dp,
                    color = if (swatch.selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    shape = CircleShape,
                ),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = swatch.label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ColorSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    gradient: List<Color>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Brush.horizontalGradient(gradient)),
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            onValueChangeFinished = onValueChangeFinished,
        )
    }
}

/** 预览块上的文字颜色：亮底用深墨，暗底用白，保证任何自定义色下都读得清。 */
private fun contentColorOn(argb: Int): Color =
    if (AndroidColor.luminance(argb) > 0.5f) Color(0xFF1A1A1A) else Color.White

/** 与取色器一致的八位十六进制显示，形如 #AARRGGBB。 */
private fun hexArgbOf(argb: Int): String = String.format(Locale.US, "#%08X", argb)

/**
 * 解析用户输入的十六进制颜色。
 *
 * 六位 `RRGGBB` 视为不透明，八位 `AARRGGBB` 保留透明度，其余长度一律判为非法。
 */
private fun parseArgbText(text: String): Int? {
    val digits = text.removePrefix("#")
    if (digits.isEmpty() || digits.any { it !in '0'..'9' && it !in 'A'..'F' }) return null
    return when (digits.length) {
        6 -> (0xFF000000L or digits.toLong(16)).toInt()
        8 -> digits.toLong(16).toInt()
        else -> null
    }
}
