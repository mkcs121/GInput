package com.jetpiggy.ginput.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jetpiggy.ginput.R
import com.jetpiggy.ginput.keyboard.ThemePhotoFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val CUSTOM_PIN_PREVIEW_MIN_HEIGHT_DP = 700

private val BackgroundSwatches = listOf(
    0xFF1F2430.toInt(),
    0xFF121316.toInt(),
    0xFF1E293B.toInt(),
    0xFF2B2118.toInt(),
    0xFF1A2E26.toInt(),
    0xFFE6E8EC.toInt(),
    0xFFF4EFE6.toInt(),
    0xFFE8EEF5.toInt(),
    0xFFF5E6EB.toInt(),
    0xFFE4F0E8.toInt(),
)

private val KeySwatches = listOf(
    0xFF343B4D.toInt(),
    0xFF2A2B30.toInt(),
    0xFF334155.toInt(),
    0xFF473729.toInt(),
    0xFF284237.toInt(),
    0xFFFFFFFF.toInt(),
    0xFFFCF8F2.toInt(),
    0xFFF3F6FA.toInt(),
    0xFFFFF5F8.toInt(),
    0xFFF2FAF5.toInt(),
)

private val FunctionKeySwatches = listOf(
    0xFF282E3D.toInt(),
    0xFF1E2025.toInt(),
    0xFF243247.toInt(),
    0xFF3A2C20.toInt(),
    0xFF1F362C.toInt(),
    0xFFC8CDD4.toInt(),
    0xFFD8CBB8.toInt(),
    0xFFC8D7EA.toInt(),
    0xFFE8C8D4.toInt(),
    0xFFC5DEC9.toInt(),
)

private val AccentSwatches = listOf(
    0xFF6B9EFF.toInt(),
    0xFF2F62D1.toInt(),
    0xFF00897B.toInt(),
    0xFFE65100.toInt(),
    0xFFD81B60.toInt(),
    0xFF7E57C2.toInt(),
    0xFFFBC02D.toInt(),
    0xFF2E7D32.toInt(),
    0xFF00ACC1.toInt(),
    0xFFE53935.toInt(),
)

private val RememberedChipSwatches = listOf(
    0xFF1A3154.toInt(),
    0xFF0D393A.toInt(),
    0xFF163524.toInt(),
    0xFF3D2818.toInt(),
    0xFF44212E.toInt(),
    0xFFDBEAFE.toInt(),
    0xFFC0F0E4.toInt(),
    0xFFCFE5D2.toInt(),
    0xFFF7E4BA.toInt(),
    0xFFFAD4E1.toInt(),
)

private val RememberedTextSwatches = listOf(
    0xFF93C5FD.toInt(),
    0xFF84F0D6.toInt(),
    0xFF98E0B2.toInt(),
    0xFFF6CD7C.toInt(),
    0xFFF7BDD0.toInt(),
    0xFF1E40AF.toInt(),
    0xFF0A4F4B.toInt(),
    0xFF144A2E.toInt(),
    0xFF6B4200.toInt(),
    0xFF802345.toInt(),
)

/**
 * 自訂主題與相片背景頁：頂部即時預覽鍵盤，下面可從相簿選擇相片背景、調整遮罩深淺與色調、
 * 自選底色／按鍵／功能鍵／強調色／記憶字配色、按鍵不透明度以及磨砂玻璃效果。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomThemePage(
    keyboard: KeyboardSettings,
    onChange: ((KeyboardSettings) -> KeyboardSettings) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val pinPreview = LocalConfiguration.current.screenHeightDp >= CUSTOM_PIN_PREVIEW_MIN_HEIGHT_DP
    val custom = keyboard.customTheme
    val previewKeyboard = keyboard.copy(theme = KeyboardTheme.Custom)
    val photoFailedMessage = stringResource(R.string.custom_theme_photo_failed)

    fun updateCustom(transform: (CustomThemeSettings) -> CustomThemeSettings) {
        onChange { it.copy(theme = KeyboardTheme.Custom, customTheme = transform(it.customTheme)) }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) { ThemePhotoFile.save(context, uri) }
            if (saved) {
                updateCustom { it.copy(photoVersion = it.photoVersion + 1) }
            } else {
                snackbar.showSnackbar(photoFailedMessage)
            }
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.custom_theme_title)) },
                navigationIcon = { BackButton(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            if (pinPreview) {
                KeyboardPreview(
                    previewKeyboard,
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp),
                )
                HorizontalDivider()
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp),
            ) {
                if (!pinPreview) {
                    KeyboardPreview(previewKeyboard, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                }

                SectionTitle(stringResource(R.string.custom_theme_photo_section))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    ) {
                        Text(
                            stringResource(
                                if (custom.hasPhoto) R.string.custom_theme_photo_change else R.string.custom_theme_photo_pick,
                            ),
                        )
                    }
                    if (custom.hasPhoto) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { ThemePhotoFile.delete(context) }
                                    updateCustom { it.copy(photoVersion = 0) }
                                }
                            },
                        ) {
                            Text(stringResource(R.string.custom_theme_photo_remove))
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.custom_theme_photo_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                if (custom.hasPhoto) {
                    PercentSliderRow(
                        title = stringResource(R.string.custom_theme_photo_scrim),
                        percent = custom.photoScrimPercent,
                        min = CustomThemeSettings.MIN_PHOTO_SCRIM,
                        max = CustomThemeSettings.MAX_PHOTO_SCRIM,
                        onPercentChange = { value -> updateCustom { it.copy(photoScrimPercent = value) } },
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.custom_theme_photo_scrim_tone),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = custom.photoDarkScrim,
                                onClick = { updateCustom { it.copy(photoDarkScrim = true) } },
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                icon = {},
                            ) {
                                Text(stringResource(R.string.custom_theme_scrim_dark))
                            }
                            SegmentedButton(
                                selected = !custom.photoDarkScrim,
                                onClick = { updateCustom { it.copy(photoDarkScrim = false) } },
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                icon = {},
                            ) {
                                Text(stringResource(R.string.custom_theme_scrim_light))
                            }
                        }
                    }
                }

                SectionTitle(stringResource(R.string.custom_theme_colors_section))
                ColorPaletteRow(
                    title = stringResource(R.string.custom_theme_color_background),
                    selectedArgb = custom.backgroundArgb,
                    swatches = BackgroundSwatches,
                    onSelect = { argb -> updateCustom { it.copy(backgroundArgb = argb) } },
                )
                ColorPaletteRow(
                    title = stringResource(R.string.custom_theme_color_key),
                    selectedArgb = custom.keyArgb,
                    swatches = KeySwatches,
                    onSelect = { argb -> updateCustom { it.copy(keyArgb = argb) } },
                )
                ColorPaletteRow(
                    title = stringResource(R.string.custom_theme_color_function_key),
                    selectedArgb = custom.functionKeyArgb,
                    swatches = FunctionKeySwatches,
                    onSelect = { argb -> updateCustom { it.copy(functionKeyArgb = argb) } },
                )
                ColorPaletteRow(
                    title = stringResource(R.string.custom_theme_color_accent),
                    selectedArgb = custom.accentArgb,
                    swatches = AccentSwatches,
                    onSelect = { argb -> updateCustom { it.copy(accentArgb = argb) } },
                )
                ColorPaletteRow(
                    title = stringResource(R.string.custom_theme_color_remembered_chip),
                    selectedArgb = custom.rememberedChipArgb,
                    swatches = RememberedChipSwatches,
                    onSelect = { argb -> updateCustom { it.copy(rememberedChipArgb = argb) } },
                )
                ColorPaletteRow(
                    title = stringResource(R.string.custom_theme_color_remembered_text),
                    selectedArgb = custom.rememberedTextArgb,
                    swatches = RememberedTextSwatches,
                    onSelect = { argb -> updateCustom { it.copy(rememberedTextArgb = argb) } },
                )

                SectionTitle(stringResource(R.string.custom_theme_style_section))
                PercentSliderRow(
                    title = stringResource(R.string.custom_theme_key_opacity),
                    percent = custom.keyAlphaPercent,
                    min = CustomThemeSettings.MIN_KEY_ALPHA,
                    max = CustomThemeSettings.MAX_KEY_ALPHA,
                    onPercentChange = { value -> updateCustom { it.copy(keyAlphaPercent = value) } },
                )
                SwitchRow(
                    title = stringResource(R.string.custom_theme_frosted_glass),
                    summary = stringResource(R.string.custom_theme_frosted_glass_summary),
                    checked = custom.frostedGlass,
                    onCheckedChange = { enabled -> updateCustom { it.copy(frostedGlass = enabled) } },
                )
                Spacer(Modifier.height(8.dp))
                ActionRow(
                    title = stringResource(R.string.custom_theme_reset),
                    summary = stringResource(R.string.custom_theme_reset_summary),
                ) {
                    scope.launch {
                        withContext(Dispatchers.IO) { ThemePhotoFile.delete(context) }
                        updateCustom { CustomThemeSettings() }
                    }
                }
            }
        }
    }
}

@Composable
private fun PercentSliderRow(
    title: String,
    percent: Int,
    min: Int,
    max: Int,
    onPercentChange: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(R.string.height_percent, percent),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = percent.toFloat(),
            onValueChange = { raw ->
                val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(min, max)
                if (snapped != percent) onPercentChange(snapped)
            },
            valueRange = min.toFloat()..max.toFloat(),
            steps = ((max - min) / 5) - 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorPaletteRow(
    title: String,
    selectedArgb: Int,
    swatches: List<Int>,
    onSelect: (Int) -> Unit,
) {
    var editingHex by rememberSaveable { mutableStateOf(false) }
    val hexText = remember(selectedArgb) { formatRgbHex(selectedArgb) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            TextButton(onClick = { editingHex = true }) {
                Text(hexText)
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (argb in swatches) {
                val color = Color(argb)
                val selected = (argb and 0x00FFFFFF) == (selectedArgb and 0x00FFFFFF)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape,
                        )
                        .clickable(role = Role.RadioButton) { onSelect(argb) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = if (color.luminance() > 0.35f) Color.Black else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
    if (editingHex) {
        HexColorDialog(
            title = title,
            initialHex = hexText,
            onConfirm = { parsed ->
                onSelect(parsed)
                editingHex = false
            },
            onDismiss = { editingHex = false },
        )
    }
}

@Composable
private fun HexColorDialog(
    title: String,
    initialHex: String,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by rememberSaveable { mutableStateOf(initialHex.removePrefix("#")) }
    val parsed = parseRgbHex(input)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { next ->
                        val cleaned = next.removePrefix("#").filter { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }.take(6)
                        input = cleaned.uppercase()
                    },
                    prefix = { Text("#") },
                    singleLine = true,
                    label = { Text(stringResource(R.string.custom_theme_hex_label)) },
                )
                if (parsed != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(parsed))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                        )
                        Text("#$input", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (parsed != null) onConfirm(parsed) },
                enabled = parsed != null,
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

private fun formatRgbHex(argb: Int): String = "#%06X".format(argb and 0x00FFFFFF)

private fun parseRgbHex(hex: String): Int? {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6) return null
    val rgb = clean.toIntOrNull(16) ?: return null
    return (0xFF000000.toInt()) or rgb
}
