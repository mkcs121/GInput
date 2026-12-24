package com.jetpiggy.ginput.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jetpiggy.ginput.R

/**
 * 工具列按鈕自訂頁：讓使用者勾選候選列空閒時顯示的工具列按鈕，並以上下鍵調整次序。
 * 至少保留一個按鈕顯示；密碼欄位仍會自動隱藏翻譯、改寫與手寫。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ToolbarPage(
    keyboard: KeyboardSettings,
    onChange: ((KeyboardSettings) -> KeyboardSettings) -> Unit,
    onBack: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.toolbar_customize)) },
                navigationIcon = { BackButton(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = { TryKeyboardBar(rememberImeStatus().isDefault) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            keyboard.toolbarOrder.forEachIndexed { index, button ->
                val enabled = button in keyboard.enabledToolbarButtons
                val name = toolbarButtonName(button)
                ToolbarConfigRow(
                    name = name,
                    summary = toolbarButtonSummary(button),
                    enabled = enabled,
                    canToggle = !enabled || keyboard.enabledToolbarButtons.size > 1,
                    canMoveUp = index > 0,
                    canMoveDown = index < keyboard.toolbarOrder.lastIndex,
                    onToggle = { on -> onChange { it.withToolbarButtonEnabled(button, on) } },
                    onMove = { offset -> onChange { it.withToolbarButtonMoved(button, offset) } },
                )
            }
            Text(
                text = stringResource(R.string.toolbar_customize_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(8.dp))
            ActionRow(
                title = stringResource(R.string.toolbar_reset),
                summary = stringResource(R.string.toolbar_reset_summary),
            ) {
                onChange {
                    it.copy(
                        toolbarOrder = KeyboardSettings.DEFAULT_TOOLBAR_ORDER,
                        enabledToolbarButtons = KeyboardSettings.DEFAULT_TOOLBAR_ENABLED,
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolbarConfigRow(
    name: String,
    summary: String,
    enabled: Boolean,
    canToggle: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: (Boolean) -> Unit,
    onMove: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .toggleable(value = enabled, enabled = canToggle, role = Role.Checkbox, onValueChange = onToggle)
                .padding(start = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = enabled, onCheckedChange = null, enabled = canToggle)
            RowText(name, summary, Modifier.padding(start = 4.dp))
        }
        IconButton(onClick = { onMove(-1) }, enabled = canMoveUp) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.scheme_move_up, name))
        }
        IconButton(onClick = { onMove(1) }, enabled = canMoveDown) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.scheme_move_down, name))
        }
    }
}

@Composable
internal fun toolbarButtonName(button: ToolbarButton): String = stringResource(
    when (button) {
        ToolbarButton.Clipboard -> R.string.toolbar_clipboard
        ToolbarButton.Handwriting -> R.string.toolbar_handwriting
        ToolbarButton.Translate -> R.string.toolbar_translate
        ToolbarButton.Rewrite -> R.string.toolbar_rewrite
        ToolbarButton.Settings -> R.string.toolbar_settings
    },
)

@Composable
private fun toolbarButtonSummary(button: ToolbarButton): String = stringResource(
    when (button) {
        ToolbarButton.Clipboard -> R.string.toolbar_item_clipboard_summary
        ToolbarButton.Handwriting -> R.string.toolbar_item_handwriting_summary
        ToolbarButton.Translate -> R.string.toolbar_item_translate_summary
        ToolbarButton.Rewrite -> R.string.toolbar_item_rewrite_summary
        ToolbarButton.Settings -> R.string.toolbar_item_settings_summary
    },
)
