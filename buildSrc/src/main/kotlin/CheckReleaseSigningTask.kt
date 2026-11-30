import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction
import java.io.File

/**
 * Fails release packaging when the upload keystore is missing or any signing
 * field is blank. Debug tasks do not depend on this, and configuration does not
 * throw — the failure happens only when this task runs.
 *
 * Passwords are not task inputs and are never printed.
 */
abstract class CheckReleaseSigningTask : DefaultTask() {
    /** Absolute path of RELEASE_STORE_FILE, or the default root release.keystore. */
    @get:Input
    abstract val storeFilePath: Property<String>

    /** True when RELEASE_STORE_FILE is set. False means the default file name. */
    @get:Input
    abstract val storeFileFromProperty: Property<Boolean>

    /** Raw RELEASE_STORE_FILE value for the error text. Empty when unset. Not a secret. */
    @get:Input
    abstract val configuredStoreFile: Property<String>

    @get:Input
    abstract val storePasswordConfigured: Property<Boolean>

    @get:Input
    abstract val keyAliasConfigured: Property<Boolean>

    @get:Input
    abstract val keyPasswordConfigured: Property<Boolean>

    @TaskAction
    fun verify() {
        val problems = mutableListOf<String>()
        if (!File(storeFilePath.get()).isFile) {
            problems += if (storeFileFromProperty.get()) {
                "RELEASE_STORE_FILE 指向的文件不存在（${configuredStoreFile.get()}）。请在 local.properties 或 CI secrets 中改为实际密钥库路径。不要把密钥库提交进仓库。"
            } else {
                "RELEASE_STORE_FILE 未设置，且项目根目录没有 release.keystore。请在 local.properties 或 CI secrets 中设置 RELEASE_STORE_FILE，或将密钥库放在项目根目录的 release.keystore。不要把密钥库提交进仓库。"
            }
        }
        if (!storePasswordConfigured.get()) {
            problems += "RELEASE_STORE_PASSWORD 为空。请在 local.properties 或 CI secrets 中填写密钥库口令。不要写入仓库。"
        }
        if (!keyAliasConfigured.get()) {
            problems += "RELEASE_KEY_ALIAS 为空。请在 local.properties 或 CI secrets 中填写密钥别名。不要写入仓库。"
        }
        if (!keyPasswordConfigured.get()) {
            problems += "RELEASE_KEY_PASSWORD 为空。请在 local.properties 或 CI secrets 中填写密钥口令。不要写入仓库。"
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                buildString {
                    appendLine("Release 构建失败：发布签名未配置完整。release 包不会改用 debug 签名。")
                    appendLine("以下项目缺失。RELEASE_STORE_FILE（或项目根目录 release.keystore）、RELEASE_STORE_PASSWORD、RELEASE_KEY_ALIAS、RELEASE_KEY_PASSWORD 来自 local.properties 或 CI secrets，不要写入仓库：")
                    problems.forEach { appendLine("  - $it") }
                    append("debug 构建（assembleDebug、testDebugUnitTest）不会执行这项检查。")
                }
            )
        }
    }
}
