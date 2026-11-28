package seamain.org.typhooneyecn.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.domain.model.UserLocation
import seamain.org.typhooneyecn.domain.util.distanceKmFrom
import seamain.org.typhooneyecn.domain.util.roundKm
import seamain.org.typhooneyecn.ui.components.IntensityTag
import seamain.org.typhooneyecn.ui.components.LegendDot
import seamain.org.typhooneyecn.ui.components.TyphoonTrackMap
import seamain.org.typhooneyecn.ui.theme.TrackForecastColor
import seamain.org.typhooneyecn.ui.theme.trackHistoryColor
import seamain.org.typhooneyecn.ui.theme.UserLocationColor
import seamain.org.typhooneyecn.ui.theme.Wind10Color
import seamain.org.typhooneyecn.ui.theme.Wind12Color
import seamain.org.typhooneyecn.ui.theme.Wind7Color
import seamain.org.typhooneyecn.ui.util.IntensityLevel
import seamain.org.typhooneyecn.ui.util.currentIntensity
import seamain.org.typhooneyecn.ui.util.displayName
import seamain.org.typhooneyecn.ui.util.formatObservationTime
import seamain.org.typhooneyecn.ui.util.intensityColor
import seamain.org.typhooneyecn.ui.util.latestPoint
import seamain.org.typhooneyecn.ui.util.windForceLabel
import seamain.org.typhooneyecn.ui.util.windRadii10
import seamain.org.typhooneyecn.ui.util.windRadii12
import seamain.org.typhooneyecn.ui.util.windRadii7
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 全屏台风路径图：可缩放拖动，底部浮层显示图例。 */
@Composable
fun MapScreen(
    typhoon: Typhoon,
    userLocation: UserLocation?,
    onBack: () -> Unit
) {
    val level = typhoon.currentIntensity()
    val last = typhoon.latestPoint()
    Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface)) {
        TyphoonTrackMap(
            history = typhoon.points,
            forecast = typhoon.forecastPoints,
            historyLineColor = trackHistoryColor,
            forecastColor = TrackForecastColor,
            userLocation = userLocation,
            interactive = true,
            modifier = Modifier.fillMaxSize()
        )

        Row(
            Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                backgroundColor = MiuixTheme.colorScheme.surfaceContainer,
                cornerRadius = 20.dp,
                minHeight = 40.dp,
                minWidth = 40.dp,
                modifier = Modifier.shadow(6.dp, CircleShape)
            ) {
                Icon(MiuixIcons.Back, contentDescription = "返回", tint = MiuixTheme.colorScheme.onSurface)
            }
            Spacer(Modifier.width(10.dp))
            Row(
                Modifier
                    .shadow(6.dp, RoundedCornerShape(20.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainer, RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(typhoon.displayName(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                Spacer(Modifier.width(8.dp))
                IntensityTag(level)
            }
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 12.dp, end = 12.dp, bottom = 32.dp)
                .fillMaxWidth()
                .shadow(8.dp, RoundedCornerShape(20.dp))
                .background(MiuixTheme.colorScheme.surfaceContainer, RoundedCornerShape(20.dp))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    last?.let { windForceLabel(it.speed) } ?: "—",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onSurface
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    listOfNotNull(
                        last?.takeIf { it.speed > 0 }?.let { "${it.speed} 米/秒" },
                        last?.takeIf { it.pressure > 0 }?.let { "${it.pressure} 百帕" },
                        typhoon.distanceKmFrom(userLocation)?.let { "距您 ${it.roundKm()} 公里" }
                    ).joinToString(" · "),
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary
                )
            }
            last?.time?.let {
                Text("观测 ${formatObservationTime(it)}", fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantActions)
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IntensityLevel.graded.forEach { LegendDot(intensityColor(it), it.label) }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LegendDot(TrackForecastColor, "中国预报", dashed = true)
                if (userLocation != null) LegendDot(UserLocationColor, "我的位置")
                if (last?.windRadii7() != null) LegendDot(Wind7Color, "七级风圈")
                if (last?.windRadii10() != null) LegendDot(Wind10Color, "十级风圈")
                if (last?.windRadii12() != null) LegendDot(Wind12Color, "十二级风圈")
            }
        }
    }
}
