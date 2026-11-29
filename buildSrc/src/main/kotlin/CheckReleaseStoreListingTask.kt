import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction

/**
 * Fails a release build when store-listing fields are blank or still the
 * developer-name placeholder. Debug tasks do not depend on this.
 */
abstract class CheckReleaseStoreListingTask : DefaultTask() {
    @get:Input
    abstract val developerName: Property<String>

    @get:Input
    abstract val contactEmail: Property<String>

    @get:Input
    abstract val icpFilingNo: Property<String>

    @get:Input
    abstract val mapReviewNo: Property<String>

    @get:Input
    abstract val developerNamePlaceholder: Property<String>

    @TaskAction
    fun verify() {
        val placeholder = developerNamePlaceholder.get()
        val problems = listOf(
            "DEVELOPER_NAME" to developerName.get(),
            "CONTACT_EMAIL" to contactEmail.get(),
            "ICP_FILING_NO" to icpFilingNo.get(),
            "MAP_REVIEW_NO" to mapReviewNo.get(),
        ).mapNotNull { (name, raw) ->
            val value = raw.trim()
            when {
                value.isEmpty() ->
                    "$name 为空。请在项目根目录 local.properties 或同名环境变量中填写真实值。"
                name == "DEVELOPER_NAME" && value == placeholder ->
                    "$name 仍是默认占位值「$placeholder」。请改为实际的个人信息处理者名称。"
                else -> null
            }
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                buildString {
                    appendLine("Release 构建失败：上架必填信息未配置完整。")
                    appendLine("以下项目为空或仍是默认占位值。请在 local.properties 或 CI 环境变量中填写真实值，不要提交 local.properties 或密钥：")
                    problems.forEach { appendLine("  - $it") }
                    append("debug 构建（assembleDebug、testDebugUnitTest）不会执行这项检查。")
                }
            )
        }
    }
}
