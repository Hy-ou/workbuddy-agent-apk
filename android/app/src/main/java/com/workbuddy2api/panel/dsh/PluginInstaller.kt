package com.workbuddy2api.panel.dsh

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 社区插件安装：与 DSH 官方行为一致 —— 在 profile 目录里用 pnpm 安装。
 *
 * 两个坑（都是真机踩出来的）：
 * 1. 不能装到内核树（`/sdcard/WorkBuddy/dsh/...`）：npm/pnpm 的原子重命名会被 FUSE 拒绝
 *    （`The operation was rejected by your operating system`）。
 * 2. DSH 只从 profile 目录（`dshhome/profiles/web`）解析插件包名，装到别处会
 *    `ERR_MODULE_NOT_FOUND ... imported from profiles/web`。
 *
 * 命令行工具（扩展中心）仍装到 `home/tools`（应用私有目录，npm 可正常写入）。
 */
object PluginInstaller {

    private const val REGISTRY = "https://registry.npmmirror.com"
    private val SAFE_PKG = Regex("^@?[a-zA-Z0-9][a-zA-Z0-9._-]*(/[a-zA-Z0-9][a-zA-Z0-9._-]*)?(@[a-zA-Z0-9._-]+)?$")

    data class Result(val ok: Boolean, val output: String)

    fun profileDir(homeDir: File): File = File(homeDir, "dshhome/profiles/web")

    /** 拆出包名与可选精确版本：`dsh-foo@1.2.3` / `@scope/name@1.2.3` / `@scope/name`。 */
    internal fun splitSpec(spec: String): Pair<String, String?> {
        val at = spec.lastIndexOf('@')
        if (at <= 0) return spec to null
        val name = spec.substring(0, at)
        val version = spec.substring(at + 1)
        return if (name.isNotEmpty() && version.isNotEmpty()) name to version else spec to null
    }

    internal fun packageNameOf(spec: String): String = splitSpec(spec).first

    /** 解析 node_modules 路径时统一用 `/` 分隔（scoped 包 `@scope/name` 也适用）。 */
    internal fun installedPackageDir(profileDir: File, pkgName: String): File =
        File(profileDir, "node_modules/" + pkgName.replace("/", File.separator))

    internal fun readInstalledManifest(profileDir: File, pkgName: String): JSONObject? {
        val f = File(installedPackageDir(profileDir, pkgName), "package.json")
        if (!f.isFile) return null
        return runCatching { JSONObject(f.readText()) }.getOrNull()
    }

    /**
     * 0.3.0 的 bundle 型插件判定：package.json 里声明了 `dsh.bundle`（带 patch）。
     * `bundle` 可以是对象 `{patch: "./cordis.patch.yml"}`（patch 允许字符串或字符串数组），
     * 也兼容非标准写法里的字符串/对象；没有 `dsh.bundle` 的仍是旧式单插件包（如 wb-mobile）。
     */
    internal fun declaresBundle(manifest: JSONObject?): Boolean {
        val dsh = manifest?.optJSONObject("dsh") ?: return false
        return when (val bundle = dsh.opt("bundle")) {
            null -> false
            is String -> bundle.isNotBlank()
            is JSONObject -> when (val patch = bundle.opt("patch")) {
                is String -> patch.isNotBlank()
                is JSONArray -> patch.length() > 0
                else -> false
            }
            else -> false
        }
    }

    private fun node(context: Context) = File(context.applicationInfo.nativeLibraryDir, "libdshnode.so")
    /** 优先纯 JS 入口：pnpm>=9 自带的 @pnpm/exe 原生二进制无法在应用数据目录执行。 */
    private fun pnpmEntry(homeDir: File): File {
        val bundled = File(homeDir, "pnpm10/bin/pnpm.cjs")
        if (bundled.isFile) return bundled
        return File(homeDir, "pnpmjs/node_modules/pnpm/bin/pnpm.cjs")
    }
    private fun npmCli(homeDir: File) = File(homeDir, "npm/bin/npm-cli.js")

    fun npmAvailable(context: Context, homeDir: File): Boolean =
        node(context).isFile && (pnpmEntry(homeDir).isFile || npmCli(homeDir).isFile)

    /**
     * 社区插件是否已装。spec 可带精确版本（`pkg@1.2.3`）：此时要求已装 manifest 的版本一致，
     * 这样旧版本（如 dsh-free-search@0.9.12 / dshmarket@1.66.45）在 0.3.0 上会显示为可“安装”（升级），
     * 而不是只给一个“卸载”按钮。
     */
    fun pluginInstalled(homeDir: File, pkg: String): Boolean {
        val (name, version) = splitSpec(pkg)
        val dir = installedPackageDir(profileDir(homeDir), name)
        if (!dir.isDirectory) return false
        if (version == null || version.isEmpty() || !version.first().isDigit()) return true
        val manifest = readInstalledManifest(profileDir(homeDir), name) ?: return false
        return manifest.optString("version") == version
    }

    fun toolInstalled(homeDir: File, pkg: String): Boolean =
        File(homeDir, "tools/node_modules/" + pkg.replace("/", File.separator)).isDirectory

    /**
     * 社区插件：`pnpm add|remove <pkg>`，工作目录是 profile。
     *
     * 0.3.0 起插件包分两类：
     *  - bundle 型（package.json 声明 `dsh.bundle`）：装/卸成功后同步 profile package.json 的
     *    `dsh.profile.bundles`（去重、保持顺序），内核才会把它的 bundle patch 当一层加载；
     *  - 旧式单插件包（如 wb-mobile）：仍由 cordis.patch.yml 的 insert 行加载。
     * bundle 同步是 best-effort：失败只追加到 output/log，不改写 pnpm 的安装结果。
     */
    suspend fun plugin(
        context: Context,
        homeDir: File,
        pkg: String,
        action: String,
    ): Result = withContext(Dispatchers.IO) {
        if (!SAFE_PKG.matches(pkg)) return@withContext Result(false, "包名不合法：$pkg")
        val dir = profileDir(homeDir)
        if (!dir.isDirectory) return@withContext Result(false, "profile 目录不存在：${dir.name}（先启动一次内核）")
        val uninstall = action == "uninstall"
        val (pkgName, _) = splitSpec(pkg)
        val entry = pnpmEntry(homeDir)
        val usePnpm = entry.isFile
        if (usePnpm) alignStoreDir(context, homeDir)
        val cmd = buildList {
            add(node(context).absolutePath)
            if (usePnpm) {
                add(entry.absolutePath)
                add(if (uninstall) "remove" else "add")
                // 卸载/pnpm remove 只认包名，带版本后缀会报 “No package found”；安装保留精确 spec
                add(if (uninstall) pkgName else pkg)
                // profile 是 pnpm workspace 根：显式 -w 更稳妥（当前 packages 只有 "." 时不写也会过）
                add("--workspace-root")
                add("--reporter=append-only")
            } else {
                add(npmCli(homeDir).absolutePath)
                add(if (uninstall) "uninstall" else "install")
                add(if (uninstall) pkgName else pkg)
                add("--no-audit"); add("--no-fund"); add("--loglevel=error")
            }
            // pnpm remove 不接受 --registry（Unknown option），只有安装时需要指定源
            if (!uninstall) add("--registry=$REGISTRY")
        }
        val r = runCommand(context, homeDir, dir, cmd, 240_000)
        if (!r.ok) {
            // 旧 profile 里若有“可变 URL tarball”依赖（如 dsh-purge-community 的 GitHub latest/download），
            // pnpm 每次 add 都会重新解析它并可能报 MISSING_TARBALL_INTEGRITY / 卡住；这里给出可操作提示。
            val hint = if (r.output.contains("MISSING_TARBALL_INTEGRITY") || r.output.contains("no \"integrity\" field")) {
                "\n提示：profile 中旧的 URL 依赖（如 dsh-purge-community）导致 pnpm 重新解析失败；" +
                    "请先在 DSH 插件页移除该插件（或重装为固定版本）后再安装。"
            } else ""
            return@withContext Result(false, (r.output + hint).trim())
        }
        val note = runCatching {
            if (uninstall) deactivateBundle(dir, pkgName) else activateBundle(dir, pkgName)
        }.getOrElse { "bundle 同步异常：${it.message ?: it.javaClass.simpleName}" }
        if (!note.isNullOrBlank()) android.util.Log.w("wbPlugin", note)
        Result(true, if (note.isNullOrBlank()) r.output else (r.output + "\n" + note).trim())
    }

    /**
     * 把已装的 bundle 包登记到 profile package.json 的 `dsh.profile.bundles`。
     * 返回 null 表示成功或无操作（非 bundle / 已登记）；否则返回提示文本（调用方仅记录，不视为失败）。
     */
    internal fun activateBundle(profileDir: File, pkgName: String): String? {
        val manifest = readInstalledManifest(profileDir, pkgName) ?: return null
        if (!declaresBundle(manifest)) return null
        val bundleName = manifest.optString("name").ifBlank { pkgName }
        val pkgFile = File(profileDir, "package.json")
        if (!pkgFile.isFile) return "bundle 登记跳过：profile package.json 不存在"
        val root = runCatching { JSONObject(pkgFile.readText()) }.getOrNull()
            ?: return "bundle 登记跳过：profile package.json 解析失败"
        val dsh = root.optJSONObject("dsh") ?: JSONObject().also { root.put("dsh", it) }
        val profile = dsh.optJSONObject("profile") ?: JSONObject().also { dsh.put("profile", it) }
        val bundles = profile.optJSONArray("bundles") ?: JSONArray().also { profile.put("bundles", it) }
        for (i in 0 until bundles.length()) {
            if (bundles.optString(i) == bundleName) return null
        }
        bundles.put(bundleName)
        return runCatching {
            writeJsonAtomic(pkgFile, root)
            "已登记 bundle：$bundleName（写入 dsh.profile.bundles，重启内核后生效）"
        }.getOrElse { "bundle 登记失败：${it.message ?: it.javaClass.simpleName}" }
    }

    /** 卸载成功后把包名从 `dsh.profile.bundles` 移除（保持其余 bundle 顺序）。 */
    internal fun deactivateBundle(profileDir: File, pkgName: String): String? {
        val pkgFile = File(profileDir, "package.json")
        if (!pkgFile.isFile) return null
        val root = runCatching { JSONObject(pkgFile.readText()) }.getOrNull()
            ?: return "bundle 注销跳过：profile package.json 解析失败"
        val profile = root.optJSONObject("dsh")?.optJSONObject("profile") ?: return null
        val bundles = profile.optJSONArray("bundles") ?: return null
        val next = JSONArray()
        var removed = false
        for (i in 0 until bundles.length()) {
            val v = bundles.optString(i)
            if (v == pkgName) { removed = true; continue }
            next.put(v)
        }
        if (!removed) return null
        profile.put("bundles", next)
        return runCatching {
            writeJsonAtomic(pkgFile, root)
            "已从 dsh.profile.bundles 移除：$pkgName"
        }.getOrElse { "bundle 注销失败：${it.message ?: it.javaClass.simpleName}" }
    }

    /** 原子写 profile 的 JSON（先写同目录临时文件再 rename，避免内核 HMR/启动读到半截文件）。 */
    private fun writeJsonAtomic(target: File, json: JSONObject) {
        // JSONObject 会把 `/` 转义成 `\/`（如 @deepseek-ai\/dsh-base），JSON 合法但难读。
        // profile package.json 是用户可见的配置，保持原样的斜杠。
        val text = json.toString(2).replace("\\/", "/") + "\n"
        val tmp = File(target.parentFile, target.name + ".wb.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.writeText(text)
            tmp.delete()
        }
    }

    /** 扩展中心 CLI 工具：装到 home/tools（私有目录）。 */
    suspend fun tool(
        context: Context,
        homeDir: File,
        pkg: String,
        action: String,
    ): Result = withContext(Dispatchers.IO) {
        if (!SAFE_PKG.matches(pkg)) return@withContext Result(false, "包名不合法：$pkg")
        val target = File(homeDir, "tools").apply { mkdirs() }
        val pkgJson = File(target, "package.json")
        if (!pkgJson.isFile) pkgJson.writeText("""{"name":"wb-tools","private":true}""")
        val cmd = listOf(
            node(context).absolutePath,
            npmCli(homeDir).absolutePath,
            if (action == "uninstall") "uninstall" else "install",
            pkg,
            "--prefix", target.absolutePath,
            "--registry=$REGISTRY",
            "--no-audit", "--no-fund", "--omit=dev", "--loglevel=error",
        )
        runCommand(context, homeDir, target, cmd, 240_000)
    }

    /**
     * pnpm 会检查 node_modules/.modules.yaml 里记录的 storeDir 是否与当前版本一致，
     * 不一致直接报 ERR_PNPM_UNEXPECTED_STORE 并拒绝安装。profile 最初由别的 pnpm 版本装过，
     * 这里把记录改成当前 pnpm 期望的位置（并建好目录），让 add/remove 能跑。
     */
    internal fun alignStoreDir(context: Context, homeDir: File) {
        val modules = File(profileDir(homeDir), "node_modules/.modules.yaml")
        if (!modules.isFile) return
        val store = File(context.filesDir, ".local/share/pnpm/store/v10")
        runCatching { store.mkdirs() }
        runCatching {
            val text = modules.readText()
            val updated = text.replace(
                Regex("\"storeDir\":\\s*\"[^\"]*\""),
                "\"storeDir\": \"" + store.absolutePath + "\"",
            )
            if (updated != text) modules.writeText(updated)
        }
    }

    private fun runCommand(
        context: Context,
        homeDir: File,
        workDir: File,
        cmd: List<String>,
        timeoutMs: Long,
    ): Result {
        val env = HashMap<String, String>()
        env["PATH"] = listOf(
            File(homeDir, "bin").absolutePath,
            context.applicationInfo.nativeLibraryDir,
            "/system/bin", "/system/xbin",
        ).joinToString(":")
        env["HOME"] = context.filesDir.absolutePath
        env["TMPDIR"] = context.cacheDir.absolutePath
        env["LD_LIBRARY_PATH"] = context.applicationInfo.nativeLibraryDir
        env["WB_NODE"] = File(context.applicationInfo.nativeLibraryDir, "libdshnode.so").absolutePath
        env["WB_DSH_HOME"] = homeDir.absolutePath
        env["npm_config_cache"] = File(homeDir, "npm-cache").absolutePath
        env["npm_config_update_notifier"] = "false"
        env["npm_config_fund"] = "false"
        env["npm_config_audit"] = "false"
        return runCatching {
            val pb = ProcessBuilder(cmd)
            pb.directory(workDir)
            pb.redirectErrorStream(true)
            pb.environment().putAll(env)
            val p = pb.start()
            val out = StringBuilder()
            val reader = Thread {
                runCatching { p.inputStream.bufferedReader().forEachLine { out.appendLine(it) } }
            }.apply { isDaemon = true; start() }
            val deadline = System.currentTimeMillis() + timeoutMs
            var code = -1
            while (System.currentTimeMillis() < deadline) {
                code = runCatching { p.exitValue() }.getOrDefault(-1)
                if (code >= 0) break
                Thread.sleep(150)
            }
            if (code < 0) runCatching { p.destroy() }
            reader.join(1000)
            Result(code == 0, out.toString().trim().takeLast(2000).ifBlank { "exit=$code" })
        }.getOrElse { Result(false, it.message ?: "执行失败") }
    }
}
