package seamain.org.typhooneyecn.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import seamain.org.typhooneyecn.R
import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.ui.components.EmptyState
import seamain.org.typhooneyecn.ui.components.HyperPage
import seamain.org.typhooneyecn.ui.components.PageHorizontalPadding
import seamain.org.typhooneyecn.ui.components.SectionTitle
import seamain.org.typhooneyecn.ui.util.currentIntensity
import seamain.org.typhooneyecn.ui.util.displayName
import seamain.org.typhooneyecn.ui.util.intensityColor
import seamain.org.typhooneyecn.ui.util.isActive
import seamain.org.typhooneyecn.ui.util.latestPoint
import seamain.org.typhooneyecn.ui.util.listSubtitle
import seamain.org.typhooneyecn.ui.util.windForceLevel
import seamain.org.typhooneyecn.ui.weather.OnSky
import seamain.org.typhooneyecn.ui.weather.OnSkySecondary
import seamain.org.typhooneyecn.ui.weather.computeScene
import seamain.org.typhooneyecn.ui.weather.lifetimeLabel
import seamain.org.typhooneyecn.ui.weather.skyBrush
import top.yukonga.miuix.kmp.basic.Text

/**
 * 台风列表：对应天气 App 的「城市管理」，每张卡片的背景是该台风演算出的天空色。
 * Tapping an active storm returns to its page on the home screen.
 */
@Composable
fun StormListScreen(
    typhoons: List<Typhoon>,
    onBack: () -> Unit,
    onSelect: (Typhoon) -> Unit
) {
    val now = remember { System.currentTimeMillis() }
    val active = typhoons.filter { it.isActive }.sortedByDescending { it.currentIntensity().rank }
    val recent = typhoons.filterNot { it.isActive }
    HyperPage(title = "台风列表", onBack = onBack) {
        if (typhoons.isEmpty()) {
            item("empty") {
                EmptyState(
                    title = "暂无台风",
                    summary = "西北太平洋及南海当前没有编号热带气旋。",
                    icon = ImageVector.vectorResource(R.drawable.ic_nav_typhoon)
                )
            }
        }
        if (active.isNotEmpty()) {
            item("active-title") { SectionTitle("活跃台风") }
            items(active, key = { "a-${it.id}" }) { StormSkyCard(it, now) { onSelect(it) } }
        }
        if (recent.isNotEmpty()) {
            item("recent-title") { SectionTitle("近期已停编") }
            items(recent, key = { "r-${it.id}" }) { StormSkyCard(it, now) { onSelect(it) } }
        }
    }
}

@Composable
private fun StormSkyCard(typhoon: Typhoon, nowMs: Long, onClick: () -> Unit) {
    val scene = remember(typhoon, nowMs) { computeScene(typhoon, nowMs) }
    val level = typhoon.currentIntensity()
    val last = typhoon.latestPoint()
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PageHorizontalPadding)
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(skyBrush(scene))
            .clickable(onClick = onClick)
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(typhoon.displayName(), fontSize = 22.sp, color = OnSky, fontWeight = FontWeight.Medium)
                Text(
                    typhoon.listSubtitle(),
                    fontSize = 12.sp,
                    color = OnSkySecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(intensityColor(level), CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        listOfNotNull(
                            level.label,
                            if (typhoon.isActive) null else typhoon.lifetimeLabel(nowMs)
                        ).joinToString(" · "),
                        fontSize = 13.sp,
                        color = OnSky
                    )
                }
            }
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    last?.takeIf { it.speed > 0 }?.let { windForceLevel(it.speed.toDouble()).toString() } ?: "—",
                    fontSize = 48.sp,
                    fontWeight = FontWeight.ExtraLight,
                    color = OnSky
                )
                Text("级", fontSize = 15.sp, color = OnSky, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
}
