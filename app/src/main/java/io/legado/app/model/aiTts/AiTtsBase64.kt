package io.legado.app.model.aiTts

import java.io.ByteArrayOutputStream

/**
 * 纯 Kotlin 的 base64 解码。
 *
 * 不用 android.util.Base64（JVM 单测不可用），也不用 java.util.Base64（API 26+），
 * 避免 minSdk 23 与单元测试两边踩坑。
 */
internal object AiTtsBase64 {

    private const val ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    /**
     * 遇到非法字符返回 null；`=` 填充直接忽略；不要求长度是 4 的倍数。
     */
    fun decodeOrNull(input: String): ByteArray? {
        if (input.isEmpty()) {
            return ByteArray(0)
        }
        val output = ByteArrayOutputStream(input.length * 3 / 4)
        var buffer = 0
        var bits = 0
        for (char in input) {
            if (char == '=') {
                continue
            }
            val value = ALPHABET.indexOf(char)
            if (value < 0) {
                return null
            }
            buffer = (buffer shl 6) or value
            bits += 6
            if (bits >= 8) {
                bits -= 8
                output.write((buffer shr bits) and 0xFF)
                buffer = buffer and ((1 shl bits) - 1)
            }
        }
        return output.toByteArray()
    }
}
