package com.jetpiggy.ginput.keyboard

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jetpiggy.ginput.R
import com.jetpiggy.ginput.emoji.EmojiCategory
import com.jetpiggy.ginput.emoji.EmojiItem
import kotlinx.coroutines.launch

/**
 * Emoji 面板：取代按鍵區，高度相同（keyArea）。上面是可以左右滑動切換分類的 Emoji 格，
 * 下面一行是返回鍵（回到字母頁）、分類分頁和 Delete。
 * 長按有膚色變體的 Emoji，候選列會列出各種膚色。
 */
@Composable
internal fun EmojiPanel(
    categories: List<EmojiCategory>,
    recents: List<String>,
    keyArea: Dp,
    colors: KeyboardColors,
    onKey: (KeyAction) -> Unit,
    onShowVariants: (List<String>) -> Unit,
    onBackToLetters: () -> Unit,
) {
    val dimensions = LocalKeyboardDimensions.current
    val skinTones = stringResource(R.string.emoji_skin_tones)
    val scope = rememberCoroutineScope()
    // 第 0 頁是「最近使用」，之後依序是各個分類。有最近使用就先看第 0 頁，否則看第一個分類。
    val pageCount = 1 + categories.size
    val pagerState = rememberPagerState(
        initialPage = if (recents.isNotEmpty() || categories.isEmpty()) 0 else 1,
        pageCount = { pageCount },
    )
    var userInteracted by remember { mutableStateOf(false) }
    // 分類資料稍後才載入完成且沒有最近使用時，自動切到第一個分類。
    LaunchedEffect(categories.isNotEmpty()) {
        if (categories.isNotEmpty() && recents.isEmpty() && pagerState.currentPage == 0 && !userInteracted) {
            pagerState.scrollToPage(1)
        }
    }
    val tabRowState = rememberLazyListState()
    LaunchedEffect(pagerState.currentPage) {
        val target = pagerState.currentPage
        val visible = tabRowState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
        val viewportEnd = tabRowState.layoutInfo.viewportEndOffset
        if (visible == null || visible.offset < 0 || visible.offset + visible.size > viewportEnd) {
            tabRowState.animateScrollToItem(target)
        }
    }
    // 「最近使用」停在打開分頁那一刻的次序：連按同一格會得到同一個 Emoji，不會因為剛按的跳到最前而按錯。
    // 重開面板或轉分頁再回來才用新的次序；資料稍後才載入或被清除時即時更新。
    val shownRecents = if (pagerState.currentPage == 0) {
        remember(recents.isEmpty()) { recents }
    } else {
        recents
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier
            .fillMaxWidth()
            .height(keyArea - dimensions.rowHeight),
    ) { page ->
        val shown = if (page == 0) {
            shownRecents.map { EmojiItem(it, emptyList()) }
        } else {
            categories.getOrNull(page - 1)?.items.orEmpty()
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 44.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(shown) { item ->
                PressableBox(
                    modifier = Modifier
                        .height(44.dp)
                        .padding(2.dp),
                    color = Color.Transparent,
                    pressedColor = colors.pressedKey,
                    description = item.emoji,
                    onTap = {
                        userInteracted = true
                        onKey(KeyAction.CommitEmoji(item.emoji))
                    },
                    onLongPress = if (item.variants.isEmpty()) null else ({ onShowVariants(listOf(item.emoji) + item.variants) }),
                    longPressLabel = if (item.variants.isEmpty()) null else skinTones,
                ) {
                    Text(text = item.emoji, fontSize = 26.sp)
                }
            }
        }
    }

    KeyRow(bottom = true) {
        BackToLettersKey(colors, onBackToLetters)
        LazyRow(
            state = tabRowState,
            modifier = Modifier
                .weight(7f)
                .fillMaxHeight(),
        ) {
            item {
                CategoryTab("🕘", stringResource(R.string.emoji_recent), pagerState.currentPage == 0, colors) {
                    userInteracted = true
                    scope.launch { pagerState.animateScrollToPage(0) }
                }
            }
            itemsIndexed(categories) { index, category ->
                val pageIndex = index + 1
                CategoryTab(category.icon, categoryName(category.id), pagerState.currentPage == pageIndex, colors) {
                    userInteracted = true
                    scope.launch { pagerState.animateScrollToPage(pageIndex) }
                }
            }
        }
        DeleteKey(colors, weight = 1.5f, onKey = onKey)
    }
}

/** TalkBack 讀出的分類名稱；代號和 EmojiCatalog 一致。 */
@Composable
private fun categoryName(id: String): String = stringResource(
    when (id) {
        "smileys" -> R.string.emoji_smileys
        "people" -> R.string.emoji_people
        "nature" -> R.string.emoji_nature
        "food" -> R.string.emoji_food
        "travel" -> R.string.emoji_travel
        "activities" -> R.string.emoji_activities
        "objects" -> R.string.emoji_objects
        "symbols" -> R.string.emoji_symbols
        else -> R.string.emoji_flags
    },
)

@Composable
private fun CategoryTab(icon: String, name: String, selected: Boolean, colors: KeyboardColors, onTap: () -> Unit) {
    PressableBox(
        modifier = Modifier
            .fillMaxHeight()
            .width(44.dp)
            .padding(vertical = 5.dp, horizontal = 2.dp),
        color = if (selected) colors.functionKey else Color.Transparent,
        pressedColor = colors.pressedKey,
        description = name,
        stateDescription = if (selected) stringResource(R.string.state_selected) else null,
        onTap = onTap,
    ) {
        Text(text = icon, fontSize = 20.sp)
    }
}
