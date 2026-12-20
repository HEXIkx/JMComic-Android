package com.jmcomic.android.core

import com.jmcomic.android.core.protocol.JmConstants
import com.jmcomic.android.core.protocol.JmCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

class JmCryptoTest {

    @Test
    fun md5HexMatchesKnownVectors() {
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", JmCrypto.md5Hex(""))
        assertEquals("900150983cd24fb0d6963f7d28e17f72", JmCrypto.md5Hex("abc"))
    }

    @Test
    fun tokenUsesTimestampAndSecret() {
        val ts = 1700000000L
        val expected = md5Hex("$ts" + JmConstants.TOKEN_SECRET)
        assertEquals(expected, JmCrypto.token(ts))
        assertEquals("$ts,2.1.14", JmCrypto.tokenParam(ts, "2.1.14"))
    }

    @Test
    fun decryptRoundTrip() {
        val ts = 1700000000L
        val plain = """{"code":200,"data":"ok"}"""
        val encrypted = encryptForTest(plain, ts, JmConstants.DATA_SECRET)
        assertEquals(plain, JmCrypto.decrypt(encrypted, ts))
    }

    @Test
    fun decryptDomainServerRoundTrip() {
        val plain = """{"Server":["https://example.com"]}"""
        val encrypted = encryptForTest(plain, null, JmConstants.DOMAIN_SECRET)
        assertEquals(plain, JmCrypto.decryptDomainServer(encrypted))
    }

    @Test
    fun tryDecryptAcceptsAdjacentTimestamp() {
        val ts = 1700000000L
        val plain = """{"ok":true}"""
        val encrypted = encryptForTest(plain, ts + 1, JmConstants.DATA_SECRET)
        assertEquals(plain, JmCrypto.tryDecrypt(encrypted, ts))
    }

    @Test
    fun tryDecryptReturnsNullForGarbage() {
        assertNull(JmCrypto.tryDecrypt("not-base64!!", 1700000000L))
    }

    @Test
    fun segmentCountFollowsScrambleRules() {
        // 早于 scramble_id 的章节不切块
        assertEquals(0, JmCrypto.segmentCount(100, 220980, "00001"))
        // 220980 ~ 268850 固定 10 块
        assertEquals(10, JmCrypto.segmentCount(221000, 220980, "00001"))
        // > 421926 时用文件名哈希决定 2..18 块
        val count = JmCrypto.segmentCount(500000, 220980, "00001")
        assertTrue(count in 2..18)
        assertEquals(0, count % 2)
    }

    private fun encryptForTest(plain: String, ts: Long?, secret: String): String {
        val keyText = if (ts == null) md5Hex(secret) else md5Hex("$ts$secret")
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyText.toByteArray(), "AES"))
        val data = plain.toByteArray()
        val pad = 16 - (data.size % 16)
        val padded = ByteArray(data.size + pad) { index ->
            if (index < data.size) data[index] else pad.toByte()
        }
        return java.util.Base64.getEncoder().encodeToString(cipher.doFinal(padded))
    }

    private fun md5Hex(input: String): String =
        MessageDigest.getInstance("MD5").digest(input.toByteArray()).joinToString("") { "%02x".format(it) }
}
