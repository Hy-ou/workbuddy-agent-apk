package com.workbuddy2api.panel

import com.workbuddy2api.panel.dsh.KernelInstances
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 内核实例识别（issue #6）：/proc cmdline 匹配、端口解析与候选端口区间的纯逻辑测试。 */
class KernelInstancesTest {

    /** 真实 cmdline：argv 以 NUL 分隔。 */
    private fun cmd(port: Int) =
        "/data/app/~~abc/com.workbuddy2api.panel-xyz/lib/arm64/libdshnode.so\u0000" +
            "--expose-internals\u0000/data/data/com.workbuddy2api.panel/files/dsh-kernel/dshroot/lib/node_modules/@deepseek-ai/dsh/lib/bin.js\u0000" +
            "web\u0000--host\u0000127.0.0.1\u0000--port\u0000$port\u0000--no-open"

    @Test
    fun recognizesKernelCmdline() {
        assertTrue(KernelInstances.isKernelCmdline(cmd(8300)))
        assertTrue(KernelInstances.isKernelCmdline(cmd(8309)))
    }

    @Test
    fun rejectsNonKernelProcesses() {
        // 网关的 node：没有 bin.js + web
        assertFalse(KernelInstances.isKernelCmdline("/usr/bin/node\u0000gateway.mjs\u0000--port\u00007863"))
        // 普通 sh
        assertFalse(KernelInstances.isKernelCmdline("/system/bin/sh\u0000-c\u0000echo web"))
        // 只有 node 二进制，没有参数（比如取 UA 的瞬时进程）
        assertFalse(KernelInstances.isKernelCmdline("libdshnode.so\u0000--version"))
    }

    @Test
    fun parsesPortWithNulSeparator() {
        assertEquals(8300, KernelInstances.parsePort(cmd(8300)))
        assertEquals(8301, KernelInstances.parsePort(cmd(8301)))
    }

    @Test
    fun parsesPortWithEqualsAndSpace() {
        assertEquals(8302, KernelInstances.parsePort("... bin.js web --port=8302 --no-open"))
        assertEquals(8303, KernelInstances.parsePort("... bin.js web --port 8303"))
    }

    @Test
    fun parsePortReturnsZeroWhenAbsent() {
        assertEquals(0, KernelInstances.parsePort("... bin.js web --no-open"))
        assertEquals(0, KernelInstances.parsePort(""))
    }

    /** 端口探测必须覆盖 pickPort() 的整个顺延区间，否则「占在 8305 的旧内核」会漏检。 */
    @Test
    fun candidatePortsCoverPortRange() {
        val ports = KernelInstances.candidatePorts()
        assertEquals(10, ports.size)
        assertEquals(8300, ports.first())
        assertEquals(8309, ports.last())
    }

    /** 非法 pid 一律当「不活着」，避免误杀 0/负数。 */
    @Test
    fun aliveRejectsNonPositivePid() {
        assertFalse(KernelInstances.alive(0))
        assertFalse(KernelInstances.alive(-1))
    }
}
