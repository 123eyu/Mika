package com.wangzan101.mika.settings

import com.wangzan101.mika.core.workspace.AtomicFiles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 远程页「连法」和「用 Tailscale」的开关,存成一个小 JSON 文件(没有秘密:Tailscale 的登录状态在它自己的目录里)。
 * [mode] 为空表示没选过:已配对网关的按网关,别的按 Tailscale。[enabled] 为空表示还没进过远程页——第一次进来就打开
 * (默认允许远程访问),但没进过的人不会因为装了新版就在后台连 Tailscale。[deviceAccess] 默认开。
 */
@Serializable
data class TailscaleConfig(val mode: String? = null, val enabled: Boolean? = null, val deviceAccess: Boolean = true) {
    val on get() = enabled == true
}

class TailscaleSettings(private val dir: File) {
    private val file = File(dir, "remote-tailscale.json")
    private val mutable = MutableStateFlow(runCatching { json.decodeFromString<TailscaleConfig>(file.readText()) }.getOrNull() ?: TailscaleConfig())
    val config: StateFlow<TailscaleConfig> = mutable.asStateFlow()

    @Synchronized fun setMode(mode: String) = save(config.value.copy(mode = mode))
    @Synchronized fun setEnabled(on: Boolean) = save(config.value.copy(enabled = on))
    @Synchronized fun setDeviceAccess(on: Boolean) = save(config.value.copy(deviceAccess = on))

    private fun save(next: TailscaleConfig) {
        dir.mkdirs()
        check(AtomicFiles.write(file, json.encodeToString(TailscaleConfig.serializer(), next), durable = false)) { "Cannot save remote settings" }
        mutable.value = next
    }

    companion object {
        const val TAILSCALE = "tailscale"
        const val GATEWAY = "gateway"
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}
