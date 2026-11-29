package seamain.org.typhooneyecn.ui.legal

import seamain.org.typhooneyecn.BuildConfig

/**
 * 合规文本：隐私政策、用户协议、个人信息收集清单、第三方信息共享清单。
 *
 * 内容按本应用的实际行为撰写。上架前请由开发者核对主体名称、联系方式，
 * 并在 local.properties 中填写 DEVELOPER_NAME / CONTACT_EMAIL；修改政策内容时
 * 递增 PRIVACY_POLICY_VERSION，已同意旧版本的用户会被要求重新确认。
 *
 * [GRAVITY_SENSOR_NOTICE] 与根目录 PRIVACY.md 使用同一句话，修改时两边一起改。
 */
internal const val GRAVITY_SENSOR_NOTICE =
    "首页动态天空读取重力方向让雨丝随手机倾斜（设备没有重力传感器时改用加速度传感器），数据仅在内存中使用，不保存、不上传，应用不在前台时注销监听。"

enum class LegalDocument(val route: String, val title: String) {
    PrivacyPolicy("privacy", "隐私政策"),
    UserAgreement("agreement", "用户协议"),
    CollectedInfo("collected", "个人信息收集清单"),
    ThirdPartySharing("sharing", "第三方信息共享清单");

    companion object {
        fun fromRoute(route: String?): LegalDocument = entries.find { it.route == route } ?: PrivacyPolicy
    }
}

data class LegalSection(val heading: String?, val paragraphs: List<String>)

/** A row of the two inventory tables, rendered as a card of label/value pairs. */
data class InventoryItem(val title: String, val fields: List<Pair<String, String>>)

private val developer: String get() = BuildConfig.DEVELOPER_NAME.ifBlank { "台风眼开发者" }
private val contact: String
    get() = BuildConfig.CONTACT_EMAIL.takeIf { it.isNotBlank() }?.let { "电子邮箱：$it" }
        ?: "应用内「设置 → 关于台风眼」所列方式"

fun LegalDocument.header(): String = when (this) {
    LegalDocument.PrivacyPolicy, LegalDocument.UserAgreement ->
        "更新日期：${BuildConfig.PRIVACY_POLICY_DATE}\n生效日期：${BuildConfig.PRIVACY_POLICY_DATE}"
    else -> "本清单与《隐私政策》同步更新，更新日期：${BuildConfig.PRIVACY_POLICY_DATE}"
}

fun LegalDocument.sections(): List<LegalSection> = when (this) {
    LegalDocument.PrivacyPolicy -> privacyPolicy()
    LegalDocument.UserAgreement -> userAgreement()
    LegalDocument.CollectedInfo -> listOf(
        LegalSection(
            null,
            listOf("以下为台风眼在提供服务过程中处理的个人信息。台风眼不要求注册登录，不收集姓名、手机号、设备标识符（IMEI、Android ID、OAID、MAC 地址）、应用安装列表、通讯录、短信、剪贴板等信息。")
        )
    )
    LegalDocument.ThirdPartySharing -> listOf(
        LegalSection(
            null,
            listOf(
                "台风眼未接入任何广告、统计、推送或第三方登录 SDK。为获取台风与地图数据，应用会直接调用以下第三方服务的网络接口，相关服务方会因此接收到下列信息：",
                "本应用不进行逆地理编码，不使用系统 Geocoder，也不把经纬度发送给 Google 或其他境外地理编码服务。"
            )
        )
    )
}

fun LegalDocument.inventory(): List<InventoryItem> = when (this) {
    LegalDocument.CollectedInfo -> listOf(
        InventoryItem(
            "位置信息（经纬度）",
            listOf(
                "使用目的" to "计算台风与您的距离；查询您所在地的官方台风预警",
                "使用场景" to "您在「设置」中主动开启「所在地预警」后，打开应用及后台每小时刷新时",
                "收集方式" to "经您授权后通过系统定位服务获取。不进行逆地理编码，界面只显示坐标与距离",
                "是否必需" to "否。不开启不影响查看台风路径与沿海城市预警",
                "存储与删除" to "仅保存在本机用于后台检查；关闭「所在地预警」或撤回隐私同意时立即删除"
            )
        ),
        InventoryItem(
            "重力 / 加速度传感器",
            listOf(
                "使用目的" to "首页动态天空读取重力方向让雨丝随手机倾斜",
                "使用场景" to "应用处于前台并显示首页动态天空时",
                "收集方式" to "读取重力传感器；设备没有重力传感器时改用加速度传感器",
                "是否必需" to "否。$GRAVITY_SENSOR_NOTICE"
            )
        ),
        InventoryItem(
            "网络请求信息（IP 地址、请求时间、应用版本）",
            listOf(
                "使用目的" to "向数据服务方请求台风路径、预警与地图瓦片",
                "使用场景" to "刷新台风数据、浏览地图时",
                "收集方式" to "网络通信中由服务方被动接收，台风眼自身不保存",
                "是否必需" to "是。这是获取台风数据的必要条件"
            )
        ),
        InventoryItem(
            "通知权限状态",
            listOf(
                "使用目的" to "判断能否发送台风实时状态与预警通知",
                "使用场景" to "您主动开启台风通知时",
                "收集方式" to "读取系统授权状态，不上传",
                "是否必需" to "否"
            )
        )
    )
    LegalDocument.ThirdPartySharing -> listOf(
        InventoryItem(
            "聚合数据（juhe.cn）",
            listOf(
                "使用目的" to "获取活跃台风列表、历史路径与中央气象台预报路径",
                "共享信息" to "IP 地址、请求时间、台风编号",
                "共享方式" to "HTTPS 接口调用（不嵌入 SDK）",
                "官网" to "https://www.juhe.cn"
            )
        ),
        InventoryItem(
            "和风天气（qweather.com）",
            listOf(
                "使用目的" to "获取台风路径（备用数据源）与官方台风预警信号",
                "共享信息" to "IP 地址、请求时间；开启「所在地预警」时另含经纬度（四舍五入至小数点后两位，约 1 公里精度）",
                "共享方式" to "HTTPS 接口调用（不嵌入 SDK）",
                "官网" to "https://www.qweather.com"
            )
        ),
        InventoryItem(
            "高德地图瓦片服务（amap.com）",
            listOf(
                "使用目的" to "显示台风路径底图",
                "共享信息" to "IP 地址、所浏览区域的地图瓦片坐标",
                "共享方式" to "HTTPS 瓦片请求（不嵌入 SDK）",
                "官网" to "https://lbs.amap.com"
            )
        ),
        InventoryItem(
            "MapLibre Native（开源地图渲染库）",
            listOf(
                "使用目的" to "在本机渲染地图与台风路径",
                "共享信息" to "无。该库在本机运行，不向其开发方发送任何信息",
                "开源协议" to "BSD 2-Clause"
            )
        )
    )
    else -> emptyList()
}

private fun privacyPolicy() = listOf(
    LegalSection(
        null,
        listOf(
            "「台风眼」（以下简称“本应用”）由$developer（以下简称“我们”）开发和运营。我们深知个人信息对您的重要性，并会尽力保护您的个人信息安全。我们依据《中华人民共和国个人信息保护法》《中华人民共和国网络安全法》《常见类型移动互联网应用程序必要个人信息范围规定》等法律法规制定本政策。",
            "本应用属于“实用工具类”应用，其基本功能为查看西北太平洋热带气旋（台风）的实时路径与预报信息，无须个人信息即可使用基本功能。请您在使用前仔细阅读并充分理解本政策。"
        )
    ),
    LegalSection(
        "一、我们如何收集和使用您的个人信息",
        listOf(
            "1. 查看台风信息（基本功能）：您无需注册或登录。为获取台风数据与地图，本应用会直接访问第三方数据服务（详见《第三方信息共享清单》），服务方在网络通信中会接收到您的 IP 地址、请求时间及应用版本。我们自身不运营服务器，不保存上述信息。",
            "2. 所在地预警（可选功能，默认关闭）：在您主动开启后，我们会在申请前说明用途并请求位置权限，用于计算您与台风中心的距离，并向和风天气查询您所在地的官方台风预警。发送前坐标会四舍五入至小数点后两位（约 1 公里精度）。为在后台检查预警，最近一次位置会保存在本机；您关闭该功能或撤回同意时，我们会立即删除。拒绝授权不影响其他功能。我们不进行逆地理编码，不会把经纬度交给系统 Geocoder（部分设备会发往 Google 或厂商服务器）或任何境外服务解析地名；界面只显示坐标与距离。",
            "3. 台风通知（可选功能，默认关闭）：在您主动开启后，我们会请求通知权限，并在后台约每小时联网刷新一次台风数据，用于展示常驻状态通知与预警通知。常驻状态通知会请求系统将其提升为实时活动（在支持的系统上可能显示为状态栏胶囊）。设备重启后，已开启的后台刷新会自动恢复。此后台刷新在您同意当前版本隐私政策之后才会开始调度。您可随时在「设置」或系统设置中关闭。",
            "4. 重力 / 加速度传感器：$GRAVITY_SENSOR_NOTICE",
            "5. 我们不会收集：设备唯一标识符（IMEI、Android ID、OAID、MAC 地址）、应用安装列表、通讯录、通话记录、短信、相册、剪贴板内容等。本应用不含广告、统计、推送或第三方登录 SDK，不进行个性化推荐。"
        )
    ),
    LegalSection(
        "二、设备权限调用说明",
        listOf(
            "下列条目与安装包合并后的权限逐项对应。在您同意《用户协议》和本政策之前，本应用不申请其中任何一项，也不调度后台刷新；后台刷新组件也在同意当前版本之后才初始化。普通权限和签名权限在安装时由系统授予，不会弹出授权窗口；危险权限仅在您主动开启对应功能、并先看到用途说明后才会申请。您拒绝后 48 小时内不会再次弹出系统授权窗口，我们会改为引导您前往系统设置。您可随时在系统「设置 → 应用 → 台风眼 → 权限」中更改授权。安装包不包含 Wi-Fi 信息、唤醒锁或前台服务权限。",
            "• android.permission.INTERNET（网络）。用途：获取台风路径、预警与地图瓦片。使用时机：您同意本政策后刷新台风数据、浏览地图，以及您开启台风通知后的后台刷新。不需要运行时申请，安装时授予。",
            "• android.permission.ACCESS_NETWORK_STATE（网络状态）。用途：判断当前是否有可用网络，以决定是否发起请求，并作为后台刷新的联网条件。使用时机：刷新台风数据、加载地图瓦片、调度后台任务时。不读取 Wi-Fi 名称或设备标识。不需要运行时申请，安装时授予。",
            "• android.permission.POST_NOTIFICATIONS（通知）。用途：显示台风实时状态与预警通知。使用时机：仅当您在首页或「设置」中主动开启台风通知时。需要运行时申请（Android 13 及以上；更低版本由系统通知开关控制，不另弹授权窗口）。",
            "• android.permission.POST_PROMOTED_NOTIFICATIONS（提升通知）。用途：在您已开启「台风实时状态」后，请求系统把这条常驻通知提升为实时活动（在支持的系统上可能显示为状态栏胶囊或锁屏实时通知）。使用时机：随实时状态通知一起使用，不单独弹出授权窗口。不需要运行时申请，安装时授予；是否真正提升由系统决定。发布通知本身仍需要您授予通知权限。",
            "• android.permission.ACCESS_COARSE_LOCATION（粗略位置）与 android.permission.ACCESS_FINE_LOCATION（精确位置）。用途：计算您与台风中心的距离，并查询所在地的官方台风预警；发送给和风天气前会四舍五入到小数点后两位。不进行逆地理编码，界面只显示坐标与距离。使用时机：仅当您主动开启「所在地预警」时。需要运行时申请。浏览地图不使用定位，本应用未启用地图库的定位组件。拒绝或关闭该功能不影响查看台风路径。",
            "• android.permission.RECEIVE_BOOT_COMPLETED（开机完成广播）。用途：在设备重启后恢复您已开启的后台台风刷新（约每小时一次）。使用时机：仅当您已同意当前版本隐私政策、开启台风通知并因此登记了后台任务之后，由系统在开机时调度。应用不因此弹出授权窗口，也不读取其他个人信息。不需要运行时申请，安装时授予。",
            "• seamain.org.typhooneyecn.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION（应用内广播）。用途：供 AndroidX 把部分内部广播限制为仅本应用可接收，避免其他应用伪造。使用时机：界面与通知相关的系统库在本应用进程内通信时。不读取个人信息，不向其他应用开放。不需要运行时申请，随安装授予（签名权限）。",
            "• 重力 / 加速度传感器：不是安装包中的权限，无需运行时授权。$GRAVITY_SENSOR_NOTICE"
        )
    ),
    LegalSection(
        "三、我们如何共享、转让、公开披露您的个人信息",
        listOf(
            "我们不会出售您的个人信息，也不会向第三方转让或公开披露您的个人信息。为实现上述功能所需的第三方服务，已在《第三方信息共享清单》中逐一列明其名称、目的、信息类型与方式。",
            "根据法律法规规定，在涉及国家安全、公共安全、刑事侦查等情形时，我们可能依法提供相关信息。"
        )
    ),
    LegalSection(
        "四、我们如何存储和保护您的个人信息",
        listOf(
            "本应用产生的数据（台风数据缓存、设置项、可选的位置缓存）仅存储于您的设备本地，存储于中华人民共和国境内，不会传输至境外，也不会进行云端备份。",
            "台风数据缓存在您卸载应用、清除应用数据或撤回同意时删除；位置缓存在您关闭「所在地预警」时删除。所有网络请求均使用 HTTPS 加密传输。"
        )
    ),
    LegalSection(
        "五、您的权利",
        listOf(
            "• 查阅与删除：本应用不在服务器端保存您的个人信息。您可通过关闭相应功能、在系统设置中清除应用数据或卸载应用删除本地信息。",
            "• 撤回同意：您可在「设置 → 隐私 → 撤回隐私政策同意」中撤回本政策授权。撤回后我们将停止后台任务、删除本地数据并退出应用，但不影响撤回前基于您的同意已进行的处理。",
            "• 权限管理：您可在系统设置中随时开启或关闭位置、通知等权限。",
            "• 账号注销：本应用不提供账号体系，无需注销。"
        )
    ),
    LegalSection(
        "六、未成年人保护",
        listOf("本应用不针对未成年人提供专门服务，也不会主动收集不满十四周岁儿童的个人信息。若您是未成年人，请在监护人指导下使用本应用。")
    ),
    LegalSection(
        "七、本政策的更新",
        listOf("本政策内容发生实质变化时，我们会在您下次打开应用时以弹窗形式告知，并在取得您的同意后继续提供服务。")
    ),
    LegalSection(
        "八、如何联系我们",
        listOf("如您对本政策或个人信息保护有任何疑问、意见或投诉，可通过$contact 与我们联系，我们将在十五个工作日内答复。")
    )
)

private fun userAgreement() = listOf(
    LegalSection(
        null,
        listOf("欢迎使用「台风眼」。本协议是您与$developer 之间关于使用本应用的约定。您点击“同意”或开始使用本应用，即表示您已阅读并同意本协议。")
    ),
    LegalSection(
        "一、服务内容",
        listOf("本应用为第三方开源客户端，提供西北太平洋及南海热带气旋的实时位置、历史路径、预报路径、风圈半径与台风预警信号的查询与提醒服务。本应用免费提供，不含广告。")
    ),
    LegalSection(
        "二、数据来源与免责声明",
        listOf(
            "本应用展示的台风数据来自第三方数据服务，原始资料来源于中央气象台及各地气象部门。由于数据传输与更新存在延迟，本应用信息仅供参考，不能替代官方发布。",
            "防灾避险请以中央气象台、当地气象台发布的预警信号和当地人民政府的指令为准。因数据延迟、中断、错误或设备、网络原因导致的任何损失，我们不承担责任。",
            "本应用中由「台风眼」根据台风强度生成的“强度提醒”不属于官方预警信号，会在界面中明确标注。"
        )
    ),
    LegalSection(
        "三、使用规范",
        listOf("您应遵守中华人民共和国相关法律法规，不得利用本应用从事违法活动，不得对本应用进行反向工程以用于违法用途，不得批量抓取第三方数据服务的数据。")
    ),
    LegalSection(
        "四、知识产权",
        listOf("本应用源代码基于 Apache License 2.0 开源。地图数据版权归高德地图所有，气象数据版权归各数据提供方所有。")
    ),
    LegalSection(
        "五、服务变更与终止",
        listOf("因第三方数据服务调整、法律法规或政策要求等原因，我们可能变更、暂停或终止部分服务，并会尽可能通过应用内提示告知您。")
    ),
    LegalSection(
        "六、法律适用与争议解决",
        listOf("本协议适用中华人民共和国法律（不含港澳台地区法律）。因本协议产生的争议，双方应友好协商；协商不成的，可向开发者所在地有管辖权的人民法院提起诉讼。")
    ),
    LegalSection(
        "七、联系方式",
        listOf("如有疑问，可通过$contact 与我们联系。")
    )
)
