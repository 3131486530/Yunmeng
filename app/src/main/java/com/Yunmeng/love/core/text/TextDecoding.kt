package com.Yunmeng.love.core.text

import java.nio.charset.Charset

/**
 * 猜测文本编码并解码。
 *
 * 中文 txt 相当一部分是 GBK/ANSI，按 UTF-8 硬读会整篇乱码，章节标题也跟着乱，
 * 于是拆分全部落到「正文」一档、阅读时满屏方块。
 *
 * 判定顺序：BOM → 疑似 UTF-16（NUL 字节多）→ UTF-8 采样检查 → 不行就退回 GB18030。
 */
fun decodeTextBytes(bytes: ByteArray): String {
    if (bytes.isEmpty()) return ""

    // 1. BOM 优先
    if (bytes.size >= 3 &&
        bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
    ) {
        return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
        return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
        return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    }

    // 2. 采样前 8KB 判断，避免为了探测把整本书解两遍
    val probe = bytes.copyOfRange(0, minOf(bytes.size, 8 * 1024))

    // UTF-16 无 BOM：ASCII 与中文都会留下大量 NUL 字节
    val nulCount = probe.count { it == 0.toByte() }
    if (nulCount > probe.size / 4) {
        return String(bytes, Charsets.UTF_16LE)
    }

    val utf8Probe = String(probe, Charsets.UTF_8)
    if (utf8Probe.none { it == '\uFFFD' }) {
        return String(bytes, Charsets.UTF_8)
    }

    // 3. UTF-8 解出替换字符，按 GB18030 再试（向下兼容 GBK 与 GB2312）
    val gb = runCatching { String(bytes, Charset.forName("GB18030")) }.getOrNull()
    if (gb != null) {
        val gbProbe = String(probe, Charset.forName("GB18030"))
        if (gbProbe.count { it == '\uFFFD' } <= utf8Probe.count { it == '\uFFFD' }) {
            return gb
        }
    }
    return String(bytes, Charsets.UTF_8)
}