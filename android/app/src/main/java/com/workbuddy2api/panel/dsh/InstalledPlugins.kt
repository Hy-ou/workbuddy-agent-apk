package com.workbuddy2api.panel.dsh

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 第三方（社区）插件登记表：记录通过一键安装装入内核的 npm 插件，
 * 并让 `cordis.patch.yml` 自动 insert 它们。
 */
object InstalledPlugins {

    private const val PREFS = "wb_dsh_plugins"
    private const val KEY = "installed"

    data class Entry(val id: String, val packageName: String)

    fun list(context: Context): List<Entry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(Entry(o.optString("id"), o.optString("pkg")))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun add(context: Context, id: String, packageName: String) {
        // 安装 spec 可能是 `pkg@1.2.3` / `@scope/name@1.2.3`；登记表只保存裸包名，
        // 否则启动时按目录核对（dshhome/profiles/web/node_modules/<pkg>）会误删，或 patch 里的 name 变成带版本的非法模块名。
        val pkg = PluginInstaller.packageNameOf(packageName)
        val cleanId = PluginInstaller.packageNameOf(id).ifBlank { pkg.substringAfterLast('/') }
        val next = list(context).filterNot { it.packageName == pkg } + Entry(cleanId, pkg)
        save(context, next)
    }

    /** 按插件 id 删除（修复旧版本按包名删不掉、导致 patch 残留 wb-notify 的问题）。 */
    fun removeById(context: Context, id: String) {
        save(context, list(context).filterNot { it.id == id })
    }

    fun remove(context: Context, packageName: String) {
        val pkg = PluginInstaller.packageNameOf(packageName)
        save(context, list(context).filterNot { it.packageName == pkg })
    }

    private fun save(context: Context, items: List<Entry>) {
        val arr = JSONArray()
        items.forEach { arr.put(JSONObject().put("id", it.id).put("pkg", it.packageName)) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }
}
