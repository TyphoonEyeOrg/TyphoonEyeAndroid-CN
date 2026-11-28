package seamain.org.typhooneyecn.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import seamain.org.typhooneyecn.ui.components.HyperCard
import seamain.org.typhooneyecn.ui.components.HyperPage
import seamain.org.typhooneyecn.ui.legal.LegalDocument
import seamain.org.typhooneyecn.ui.legal.header
import seamain.org.typhooneyecn.ui.legal.inventory
import seamain.org.typhooneyecn.ui.legal.sections
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 隐私政策 / 用户协议 / 收集清单 / 共享清单，均为本地文本，无需联网即可查看。 */
@Composable
fun DocumentScreen(document: LegalDocument, onBack: () -> Unit) {
    HyperPage(title = document.title, onBack = onBack) {
        item("header") {
            Text(
                document.header(),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp)
            )
        }
        items(document.sections()) { section ->
            HyperCard(insideMargin = PaddingValues(18.dp)) {
                section.heading?.let {
                    Text(it, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(8.dp))
                }
                section.paragraphs.forEachIndexed { index, paragraph ->
                    if (index > 0) Spacer(Modifier.height(8.dp))
                    Text(paragraph, fontSize = 14.sp, lineHeight = 22.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary)
                }
            }
        }
        items(document.inventory()) { entry ->
            HyperCard(insideMargin = PaddingValues(18.dp)) {
                Text(entry.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                entry.fields.forEach { (label, value) ->
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            label,
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.width(76.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text(value, fontSize = 13.sp, lineHeight = 20.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary)
                        }
                    }
                }
            }
        }
    }
}
