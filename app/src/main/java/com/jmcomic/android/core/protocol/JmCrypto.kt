package com.jmcomic.android.core.protocol

import kotlinx.serialization.json.Json
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * 禁漫接口加解密。协议参考桌面端 `server/req.py` 与 jmcomic 库：
 * - token = md5("{ts}{secret}")，tokenparam = "{ts},{headerVer}"
 * - 响应 data：base64 -> AES/ECB -> 去末尾 padding -> UTF-8 JSON
 */
object JmCrypto {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            if (v < 0x10) sb.append('0')
            sb.append(Integer.toHexString(v))
        }
        return sb.toString()
    }

    fun token(ts: Long, secret: String = JmConstants.TOKEN_SECRET): String = md5Hex("$ts$secret")

    fun tokenParam(ts: Long, ver: String = JmConstants.HEADER_VER): String = "$ts,$ver"

    fun base64Decode(text: String): ByteArray? = try {
        // MIME 解码器容忍换行/空白，与桌面端 base64.b64decode 行为一致
        java.util.Base64.getMimeDecoder().decode(text)
    } catch (_: Exception) {
        null
    }

    fun aesEcbDecrypt(cipherBytes: ByteArray, keyText: String): ByteArray {
        val key = keyText.toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"))
        return cipher.doFinal(cipherBytes)
    }

    /**
     * 解密响应 data。失败抛 [JmCryptoException]，由调用方决定换线/重试。
     */
    fun decrypt(data: String, ts: Long, secret: String = JmConstants.DATA_SECRET): String {
        val cipherBytes = base64Decode(data) ?: throw JmCryptoException("base64 decode failed")
        val keyText = md5Hex("$ts$secret")
        val plain = aesEcbDecrypt(cipherBytes, keyText)
        if (plain.isEmpty()) throw JmCryptoException("empty plaintext")
        val pad = plain.last().toInt() and 0xFF
        if (pad !in 1..16) throw JmCryptoException("bad padding $pad")
        return String(plain, 0, plain.size - pad, Charsets.UTF_8)
    }

    /** 域名服务器响应：ts 固定为空字符串。 */
    fun decryptDomainServer(text: String): String {
        val raw = text.trim().trimStart('\uFEFF')
        val cipherBytes = base64Decode(raw) ?: throw JmCryptoException("base64 decode failed")
        val plain = aesEcbDecrypt(cipherBytes, md5Hex(JmConstants.DOMAIN_SECRET))
        val pad = plain.last().toInt() and 0xFF
        if (pad !in 1..16) throw JmCryptoException("bad padding $pad")
        return String(plain, 0, plain.size - pad, Charsets.UTF_8)
    }

    /**
     * 线上实测：同一套算法偶发解密失败（服务端多节点/时间戳漂移）。这里按多个
     * 时间戳偏移与候选密钥尝试，全部失败才返回 null，避免把可恢复问题当致命错误。
     */
    fun tryDecrypt(data: String, ts: Long): String? {
        val secrets = listOf(JmConstants.DATA_SECRET, JmConstants.TOKEN_SECRET_2)
        val offsets = longArrayOf(0, -1, 1, -2, 2)
        for (secret in secrets) {
            for (offset in offsets) {
                val text = runCatching { decrypt(data, ts + offset, secret) }.getOrNull() ?: continue
                val trimmed = text.trim()
                if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                    if (runCatching { json.parseToJsonElement(trimmed) }.isSuccess) return text
                }
            }
        }
        return null
    }

    /** 图片纵向分块数；0/2 表示无需或最小分块。 */
    fun segmentCount(epsId: Long, scrambleId: Long, pictureName: String): Int {
        if (scrambleId <= 0L) return 0
        if (epsId < scrambleId) return 0
        if (epsId < JmConstants.SCRAMBLE_268850) return 10
        val x = if (epsId > JmConstants.SCRAMBLE_421926) 8 else 10
        // 桌面端 ParseReadBook2: epsInfo.pictureName = name.split(".")[0]，
        // 分块数 md5 用的是"不带扩展名"的文件名；带扩展名会算错块数导致条纹错乱。
        val hash = md5Hex("$epsId${pictureName.substringBefore('.')}")
        var num = hash.last().code % x
        num = num * 2 + 2
        return num
    }
}

class JmCryptoException(message: String) : Exception(message)
