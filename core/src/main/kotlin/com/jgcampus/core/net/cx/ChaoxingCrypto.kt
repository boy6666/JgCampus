/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.net.cx

import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * 超星 fanyalogin 密码加密（参考 FxxkStar 实证实现，2026-12-19）：
 * DES/ECB/PKCS5Padding，key = "u2oh6Vu^"（8 字节 = 单重 DES），输出小写 hex。
 * 超星同时接受该方案与 AES/CBC 方案，本实现与 FxxkStar 线上验证一致。
 */
object ChaoxingCrypto {

    private const val KEY = "u2oh6Vu^"

    /** 密码加密为 hex 字符串（fanyalogin 的 password 字段）。 */
    fun desEncryptHex(plain: String): String {
        val spec = SecretKeySpec(KEY.toByteArray(Charsets.UTF_8), "DES")
        val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, spec)
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return encrypted.joinToString("") { "%02x".format(it) }
    }
}
