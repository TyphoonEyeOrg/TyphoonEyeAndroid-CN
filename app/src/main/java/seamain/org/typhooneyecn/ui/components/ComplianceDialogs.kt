package seamain.org.typhooneyecn.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import seamain.org.typhooneyecn.R
import seamain.org.typhooneyecn.ui.legal.LegalDocument
import seamain.org.typhooneyecn.ui.screens.DocumentScreen
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.extra.SuperDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 首次启动的《用户协议》《隐私政策》弹窗。
 *
 * Shown before anything else: until the user taps「同意」the app makes no network request,
 * schedules no background work and requests no permission. Refusing twice exits the app.
 */
@Composable
fun PrivacyConsentScreen(
    isUpdate: Boolean,
    onAgree: () -> Unit,
    onExit: () -> Unit
) {
    var viewing by rememberSaveable { mutableStateOf<LegalDocument?>(null) }
    var refusedOnce by rememberSaveable { mutableStateOf(false) }

    viewing?.let { doc ->
        androidx.activity.compose.BackHandler { viewing = null }
        DocumentScreen(document = doc, onBack = { viewing = null })
        return
    }

    Scaffold { _ ->
        Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface)) {
            Column(
                Modifier.align(Alignment.Center).padding(bottom = 160.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AppIcon(size = 88)
                Spacer(Modifier.height(14.dp))
                Text("台风眼", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
                Spacer(Modifier.height(4.dp))
                Text("西北太平洋台风实时路径", fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
        }

        SuperDialog(
            show = !refusedOnce,
            title = if (isUpdate) "隐私政策更新提示" else "用户协议与隐私政策",
            onDismissRequest = null
        ) {
            Column(
                Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = consentText(isUpdate) { viewing = it },
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary
                )
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                TextButton(text = "不同意", onClick = { refusedOnce = true }, modifier = Modifier.weight(1f))
                TextButton(
                    text = "同意",
                    onClick = onAgree,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary()
                )
            }
        }

        SuperDialog(
            show = refusedOnce,
            title = "温馨提示",
            summary = "台风眼需要您同意《用户协议》和《隐私政策》后才能为您提供台风信息服务。若您不同意，将无法使用本应用。",
            onDismissRequest = null
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                TextButton(text = "退出应用", onClick = onExit, modifier = Modifier.weight(1f))
                TextButton(
                    text = "再次查看",
                    onClick = { refusedOnce = false },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary()
                )
            }
        }
    }
}

private fun consentText(isUpdate: Boolean, onOpen: (LegalDocument) -> Unit): AnnotatedString = buildAnnotatedString {
    fun link(doc: LegalDocument) {
        withLink(LinkAnnotation.Clickable(doc.route) { onOpen(doc) }) { append("《${doc.title}》") }
    }
    if (isUpdate) {
        append("我们更新了")
        link(LegalDocument.PrivacyPolicy)
        append("，请您仔细阅读更新后的内容。")
    } else {
        append("感谢您使用台风眼！我们非常重视您的个人信息和隐私保护。使用前请仔细阅读")
        link(LegalDocument.UserAgreement)
        append("与")
        link(LegalDocument.PrivacyPolicy)
        append("，主要内容如下：")
    }
    append("\n\n1. 查看台风信息无需注册登录，我们不收集设备标识符、应用列表等信息，也不含广告与统计 SDK。")
    append("\n2. 仅当您主动开启「所在地预警」时，才会申请位置权限，用于计算与台风的距离、查询所在地预警。位置不会被用来解析地名。")
    append("\n3. 仅当您开启台风提醒时，才会申请通知权限。")
    append("\n4. 首页动态天空会读取重力或加速度传感器让雨丝随手机倾斜，数据仅在内存中使用，不保存、不上传。")
    append("\n5. 为获取台风与地图数据，应用会访问聚合数据、和风天气、高德地图等服务，详见")
    link(LegalDocument.ThirdPartySharing)
    append("与")
    link(LegalDocument.CollectedInfo)
    append("。")
    append("\n\n点击「同意」即表示您已阅读并同意上述协议。")
}

@Composable
fun AppIcon(size: Int) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp))) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_background),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.matchParentSize()
        )
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.matchParentSize().scale(1.5f)
        )
    }
}

enum class PermissionKind { Notification, Location }

/**
 * 申请系统权限前的用途说明（工信部要求：申请权限时同步告知目的）。
 * When [settingsOnly] is true (refused within 48 h, or the system will no longer prompt)
 * the confirm button opens the system settings page instead of the permission prompt.
 */
@Composable
fun PermissionRationaleDialog(
    kind: PermissionKind?,
    settingsOnly: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val title = when (kind) {
        PermissionKind.Notification -> "开启通知权限"
        PermissionKind.Location -> "使用位置信息"
        null -> ""
    }
    val summary = when (kind) {
        PermissionKind.Notification ->
            "台风眼需要通知权限，用于在通知栏显示台风实时状态、在发布台风预警时提醒您。您可随时在设置中关闭。"
        PermissionKind.Location ->
            "台风眼需要获取您的位置，用于计算您与台风中心的距离，并查询您所在地的台风预警。位置仅保存在本机；查询预警时会以约 1 公里精度发送给和风天气。关闭「所在地预警」后立即删除。"
        null -> ""
    } + if (settingsOnly) "\n\n您之前拒绝过该权限，请在系统设置中手动开启。" else ""

    SuperDialog(
        show = kind != null,
        title = title,
        summary = summary,
        onDismissRequest = onDismiss
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            TextButton(text = "暂不", onClick = onDismiss, modifier = Modifier.weight(1f))
            TextButton(
                text = if (settingsOnly) "去设置" else "继续",
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.textButtonColorsPrimary()
            )
        }
    }
}
