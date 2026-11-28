package seamain.org.typhooneyecn.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import seamain.org.typhooneyecn.ui.theme.isDarkTheme
import seamain.org.typhooneyecn.ui.util.IntensityLevel
import seamain.org.typhooneyecn.ui.util.intensityColor
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** HyperOS 页面左右留白与卡片间距。 */
val PageHorizontalPadding = 12.dp
val CardSpacing = 12.dp

private val ChineseRefreshTexts = listOf("下拉刷新", "松开刷新", "正在刷新…", "刷新成功")

/**
 * HyperOS 风格页面：大标题随滚动收起为小标题，列表带弹性越界回弹与到底触感。
 *
 * @param bottomInset extra bottom space for pages that sit above the bottom navigation bar;
 *   when null, the system navigation bar inset is used.
 */
@Composable
fun HyperPage(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomInset: Dp? = null,
    isRefreshing: Boolean? = null,
    onRefresh: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit
) {
    val scrollBehavior = MiuixScrollBehavior()
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = title,
                scrollBehavior = scrollBehavior,
                navigationIcon = { if (onBack != null) BackButton(onBack) },
                actions = actions
            )
        },
        contentWindowInsets = if (bottomInset != null) {
            WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        } else {
            WindowInsets.systemBars.union(WindowInsets.displayCutout)
        }
    ) { padding ->
        val list = @Composable {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxHeight()
                    .scrollEndHaptic()
                    .overScrollVertical()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + (bottomInset ?: 0.dp) + 16.dp
                ),
                overscrollEffect = null
            ) {
                content()
            }
        }
        if (isRefreshing != null) {
            PullToRefresh(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                pullToRefreshState = rememberPullToRefreshState(),
                contentPadding = PaddingValues(top = padding.calculateTopPadding()),
                topAppBarScrollBehavior = scrollBehavior,
                refreshTexts = ChineseRefreshTexts
            ) { list() }
        } else {
            list()
        }
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack, modifier = Modifier.padding(start = 16.dp)) {
        Icon(
            imageVector = MiuixIcons.Back,
            contentDescription = "返回",
            tint = MiuixTheme.colorScheme.onBackground
        )
    }
}

/** HyperOS 白色圆角卡片（页面左右 12dp 留白）。 */
@Composable
fun HyperCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    insideMargin: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PageHorizontalPadding)
            .padding(bottom = CardSpacing),
        insideMargin = insideMargin,
        pressFeedbackType = if (onClick != null) top.yukonga.miuix.kmp.utils.PressFeedbackType.Sink
        else top.yukonga.miuix.kmp.utils.PressFeedbackType.None,
        showIndication = onClick != null,
        onClick = onClick,
        content = content
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    SmallTitle(text = text, modifier = modifier)
}

/** Text colour for an intensity on light / dark cards (yellow needs a darker tone on white). */
@Composable
@ReadOnlyComposable
fun intensityTextColor(level: IntensityLevel): Color {
    val base = intensityColor(level)
    return if (!isDarkTheme && level == IntensityLevel.STS) Color(0xFFB88700) else base
}

@Composable
fun IntensityTag(level: IntensityLevel, modifier: Modifier = Modifier, label: String = level.label) {
    val color = intensityColor(level)
    Row(
        modifier = modifier
            .background(color.copy(alpha = if (isDarkTheme) 0.22f else 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Spacer(Modifier.width(5.dp))
        Text(text = label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = intensityTextColor(level))
    }
}

/** Small tag used for data mode / cache state. */
@Composable
fun StatusTag(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .background(color.copy(alpha = if (isDarkTheme) 0.22f else 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 3.dp),
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        color = color
    )
}

@Composable
fun MetricItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    valueColor: Color = MiuixTheme.colorScheme.onSurface
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        Text(text = value, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = valueColor, maxLines = 1)
        if (supporting != null) {
            Text(text = supporting, fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantActions, maxLines = 1)
        }
    }
}

@Composable
fun LegendDot(color: Color, label: String, dashed: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (dashed) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(3) { Box(Modifier.size(width = 4.dp, height = 2.dp).background(color, RoundedCornerShape(1.dp))) }
            }
        } else {
            Box(Modifier.size(8.dp).background(color, CircleShape))
        }
        Spacer(Modifier.width(5.dp))
        Text(text = label, fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

/** Centered empty / error state inside a card. */
@Composable
fun EmptyState(
    title: String,
    summary: String? = null,
    icon: ImageVector? = null,
    primaryAction: Pair<String, () -> Unit>? = null,
    secondaryAction: Pair<String, () -> Unit>? = null
) {
    HyperCard(insideMargin = PaddingValues(horizontal = 20.dp, vertical = 28.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions
                )
                Spacer(Modifier.height(12.dp))
            }
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                color = MiuixTheme.colorScheme.onSurface
            )
            if (summary != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = summary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
            if (primaryAction != null || secondaryAction != null) {
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    secondaryAction?.let { (label, action) ->
                        TextButton(text = label, onClick = action, modifier = Modifier.weight(1f, fill = false))
                    }
                    primaryAction?.let { (label, action) ->
                        TextButton(
                            text = label,
                            onClick = action,
                            colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary(),
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
        }
    }
}

/** Plain disclaimer text at the bottom of a page. */
@Composable
fun FootNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 8.dp),
        fontSize = 12.sp,
        lineHeight = 18.sp,
        color = MiuixTheme.colorScheme.onSurfaceVariantActions
    )
}
