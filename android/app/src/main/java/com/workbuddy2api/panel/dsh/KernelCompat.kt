package com.workbuddy2api.panel.dsh

import android.app.Application
import com.workbuddy2api.panel.util.HostLog
import java.io.File
import org.json.JSONObject

/**
 * 0.3.0 内核的宿主侧兼容迁移。
 *
 * 两件与内核升级相关、但只能由 App 在启动内核前兜底的事：
 *
 * 1. 旧 dsh-purge-community 的 `unrestricted` / `redteam` agent preset 里有一行
 *    `@deepseek-ai/dsh-tool-subagent-control/list-agents`。0.3.0 把 list-agents 合进了
 *    `dsh-tool-subagent-control` 主入口，这个子路径不再导出，preset 激活直接报
 *    ERR_PACKAGE_PATH_NOT_EXPORTED，导致 `unrestricted` 注册回滚、新建会话报
 *    `agent-preset/not-found: Unknown agent preset: unrestricted`。
 *    这里在每次启动时扫用户 preset 与插件自带模板，删掉这行（保留备份）。
 *
 * 2. 用户把 DSH 模型提供方配成本地网关（127.0.0.1:7863/v1）。网关端口被占用时会
 *    顺延到 7864…，但 profile 里的 baseURL 不会跟着变，表现为
 *    `Connection error: connect ECONNREFUSED 127.0.0.1:7863`。
 *    这里读 gateway/config.json 的 listen 端口，把 profile 里落在网关端口段
 *    （7863-7872）的 baseURL 同步到实际端口，并顺手把 `http:127.0.0.1` 这种缺
 *    双斜杠的写法规范成 `http://127.0.0.1`。
 */
object KernelCompat {

    private const val TAG = "KernelCompat"
    private const val OBSOLETE_ID = "tool-subagent-list-agents"
    private const val OBSOLETE_NAME = "@deepseek-ai/dsh-tool-subagent-control/list-agents"
    private const val PRESET_BACKUP_SUFFIX = ".pre-0.3.0.bak"
    private const val PROFILE_BACKUP_SUFFIX = ".pre-gateway-sync.bak"

    private val GATEWAY_BASE_URL = Regex(
        "(?m)^([ \\t]*)baseURL:[ \\t]*([\"']?)(?:https?:/*)?(?:127\\.0\\.0\\.1|localhost):" +
            "(786[3-9]|787[0-2])/v1\\2[ \\t]*$",
    )

    fun apply(home: File, kernelVersion: String) {
        applyPresetMigration(home, kernelVersion)
    }

    /** 只对 0.3.x 内核做 preset 迁移：0.2.x 里 list-agents 是独立导出的。 */
    private fun applyPresetMigration(home: File, kernelVersion: String) {
        if (!kernelVersion.startsWith("0.3")) return
        val dshHome = File(home, "dshhome")
        val candidates = ArrayList<File>()
        collectYaml(File(dshHome, ".agent-presets"), candidates)
        collectYaml(File(dshHome, "profiles/web/node_modules/dsh-purge-community/presets"), candidates)
        var changed = 0
        for (f in candidates) {
            val text = runCatching { f.readText() }.getOrNull() ?: continue
            if (!text.contains(OBSOLETE_NAME)) continue
            val fixed = stripObsoleteEntry(text)
            if (fixed == text) continue
            runCatching {
                val bak = File(f.parentFile, f.name + PRESET_BACKUP_SUFFIX)
                if (!bak.isFile) f.copyTo(bak, overwrite = false)
                f.writeText(fixed)
                changed++
                HostLog.i(TAG, "已移除 0.3.0 不兼容 preset 行: ${f.absolutePath}")
            }.onFailure { HostLog.w(TAG, "preset 迁移失败 ${f.absolutePath}: ${it.message}") }
        }
        if (changed > 0) HostLog.i(TAG, "preset 兼容迁移完成：$changed 个文件")
    }

    private fun collectYaml(dir: File, out: MutableList<File>) {
        if (!dir.isDirectory) return
        dir.listFiles()?.forEach { f ->
            if (f.isDirectory) collectYaml(f, out)
            else if (f.isFile && f.name.endsWith(".yml")) out.add(f)
        }
    }

    /**
     * 删除 `- id: tool-subagent-list-agents` 开始的条目，直到下一个同级/更浅缩进的
     * `- ` 条目或文件结束。只在该条目确实包含旧包名时删除，避免误删同名自定义条目。
     */
    internal fun stripObsoleteEntry(text: String): String {
        if (!text.contains(OBSOLETE_NAME)) return text
        val lines = text.split("\n")
        val out = ArrayList<String>(lines.size)
        var i = 0
        var removed = false
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            if (!trimmed.startsWith("- id: $OBSOLETE_ID")) {
                out.add(line)
                i++
                continue
            }
            val indent = line.takeWhile { it == ' ' || it == '\t' }.length
            var end = i + 1
            var hasName = false
            while (end < lines.size) {
                val next = lines[end]
                val nextTrimmed = next.trim()
                if (nextTrimmed.startsWith("- ")) {
                    val nextIndent = next.takeWhile { it == ' ' || it == '\t' }.length
                    if (nextIndent <= indent) break
                }
                if (nextTrimmed.contains(OBSOLETE_NAME)) hasName = true
                end++
            }
            if (hasName) {
                i = end
                removed = true
                // 跳过条目后紧跟的一行空行，避免留下双空行
                if (i < lines.size && lines[i].isBlank() && out.isNotEmpty() && out.last().isBlank()) i++
                continue
            }
            out.add(line)
            i++
        }
        return if (removed) out.joinToString("\n") else text
    }

    /** 把 profile 中指向本地网关的 baseURL 同步到 gateway config 的真实端口。 */
    fun syncGatewayBaseUrl(app: Application, home: File) {
        val port = gatewayPort(app) ?: return
        val patch = File(home, "dshhome/profiles/web/cordis.patch.yml")
        if (!patch.isFile) return
        val text = runCatching { patch.readText() }.getOrNull() ?: return
        var hits = 0
        val fixed = GATEWAY_BASE_URL.replace(text) { m ->
            hits++
            val quote = m.groupValues[2]
            m.groupValues[1] + "baseURL: " + quote + "http://127.0.0.1:$port/v1" + quote
        }
        if (hits == 0 || fixed == text) return
        runCatching {
            val bak = File(patch.parentFile, patch.name + PROFILE_BACKUP_SUFFIX)
            if (!bak.isFile) patch.copyTo(bak, overwrite = false)
            patch.writeText(fixed)
            HostLog.i(TAG, "DSH 模型 baseURL 已同步到本地网关端口 $port（$hits 处）")
        }.onFailure { HostLog.w(TAG, "同步 baseURL 失败: ${it.message}") }
    }

    /**
     * 修复「可变 GitHub tarball 依赖」卡死 pnpm 的问题。
     *
     * 旧 dsh-purge-community 以
     * `https://github.com/.../releases/latest/download/dsh-purge-community.tgz`
     * 形式装进 profile。pnpm 10.34.7 在已有 node_modules 时解析这种依赖会报
     * ERR_PNPM_MISSING_TARBALL_INTEGRITY，导致 Plugins 页和宿主社区插件安装/卸载
     * 全部失败。把已安装的包打成 profile/vendor/<name>-<version>.tgz，依赖改成
     * file: 引用，并删掉旧 lockfile（下一次 pnpm 操作会重新生成），安装即可恢复。
     */
    fun repairMutableTarballDeps(home: File) {
        val profile = File(home, "dshhome/profiles/web")
        val pkgFile = File(profile, "package.json")
        if (!pkgFile.isFile) return
        val root = runCatching { JSONObject(pkgFile.readText()) }.getOrNull() ?: return
        val deps = root.optJSONObject("dependencies") ?: return
        val nodeModules = File(profile, "node_modules")
        val vendorDir = File(profile, "vendor")
        var changed = false
        val names = deps.keys()
        while (names.hasNext()) {
            val name = names.next()
            val spec = deps.optString(name).trim()
            if (!spec.startsWith("http", ignoreCase = true) ||
                !spec.substringBefore('?').endsWith(".tgz", ignoreCase = true)
            ) continue
            val installed = File(nodeModules, name.replace("/", File.separator))
            val manifest = File(installed, "package.json")
            if (!installed.isDirectory || !manifest.isFile) continue
            val version = runCatching {
                JSONObject(manifest.readText()).optString("version").trim()
            }.getOrNull().orEmpty()
            if (version.isBlank()) continue
            val safeName = name.replace("@", "").replace("/", "-")
            val tgz = File(vendorDir, "$safeName-$version.tgz")
            if (!tgz.isFile || tgz.length() == 0L) {
                vendorDir.mkdirs()
                val ok = runCatching {
                    val p = ProcessBuilder(
                        "/system/bin/tar", "-czf", tgz.absolutePath,
                        "-C", nodeModules.absolutePath, name,
                    ).redirectErrorStream(true).start()
                    p.inputStream.readBytes()
                    p.waitFor()
                    p.exitValue() == 0 && tgz.isFile && tgz.length() > 0L
                }.getOrDefault(false)
                if (!ok) {
                    HostLog.w(TAG, "tarball 依赖 vendoring 失败：$name")
                    continue
                }
            }
            deps.put(name, "file:vendor/${tgz.name}")
            changed = true
            HostLog.i(TAG, "tarball 依赖已 vendoring：$name@$version")
        }
        if (!changed) {
            // 兼容旧版本写出的 JSONObject 转义斜杠（`@deepseek-ai\/dsh-base`），只做无副作用规范化。
            val current = runCatching { pkgFile.readText() }.getOrNull()
            if (current != null && current.contains("\\/")) {
                runCatching { pkgFile.writeText(current.replace("\\/", "/")) }
                    .onFailure { HostLog.w(TAG, "规范化 package.json 失败: ${it.message}") }
            }
            return
        }
        runCatching {
            val bak = File(pkgFile.parentFile, pkgFile.name + PROFILE_BACKUP_SUFFIX)
            if (!bak.isFile) pkgFile.copyTo(bak, overwrite = false)
            pkgFile.writeText(root.toString(2).replace("\\/", "/"))
            val lock = File(profile, "pnpm-lock.yaml")
            if (lock.isFile) {
                val lockBak = File(profile, lock.name + PROFILE_BACKUP_SUFFIX)
                if (!lockBak.isFile) lock.copyTo(lockBak, overwrite = false)
                lock.delete()
            }
            HostLog.i(TAG, "profile 依赖修复完成；旧 pnpm-lock 已删除，下次安装会重建")
        }.onFailure { HostLog.w(TAG, "profile 依赖修复写入失败: ${it.message}") }
    }

    private fun gatewayPort(app: Application): Int? {
        val cfg = File(app.filesDir, "gateway/config.json")
        if (!cfg.isFile) return null
        val listen = runCatching {
            JSONObject(cfg.readText()).optString("listen").trim()
        }.getOrNull().orEmpty()
        val port = listen.substringAfterLast(':').toIntOrNull() ?: return null
        return port.takeIf { it in 7863..7872 }
    }
}
