package com.kekestudio.kimchi

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 로그인 정보(ChatGPT 토큰·API 키) 금고 — 4중 보호
 *  1) 하드웨어 키: Android Keystore(가능하면 StrongBox 보안칩)의 AES-256 키. 키는 기기 밖으로 못 나간다.
 *  2) 암호화: AES-GCM(위변조 감지)으로만 저장, 평문 저장 없음. 값마다 새 IV.
 *  3) 앱 잠금: 앱을 열 때 지문·얼굴·화면잠금 확인(설정에서 켜고 끔, 기본 켬).
 *  4) 유출 차단: 백업·기기 이전 제외, 설정 화면 캡처·녹화 차단, 키는 화면에 다시 보여 주지 않음.
 */
object SecureBox {
    private const val ALIAS = "kimchi_vault_key"
    private const val FILE = "kimchi_vault"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        fun gen(strongBox: Boolean): SecretKey {
            val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .apply { if (strongBox && Build.VERSION.SDK_INT >= 28) setIsStrongBoxBacked(true) }
                .build()
            kg.init(spec); return kg.generateKey()
        }
        return runCatching { gen(true) }.getOrElse { gen(false) }
    }

    /** 이 기기의 키가 보안칩(StrongBox)·하드웨어에 있는지(설정 화면 표시용) */
    fun hardwareInfo(): String = runCatching {
        val k = key()
        val f = javax.crypto.SecretKeyFactory.getInstance(k.algorithm, "AndroidKeyStore")
        val info = f.getKeySpec(k, android.security.keystore.KeyInfo::class.java) as android.security.keystore.KeyInfo
        if (Build.VERSION.SDK_INT >= 31) when (info.securityLevel) {
            KeyProperties.SECURITY_LEVEL_STRONGBOX -> "보안칩(StrongBox)"
            KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> "하드웨어 보안 영역(TEE)"
            else -> "소프트웨어"
        } else if (@Suppress("DEPRECATION") info.isInsideSecureHardware) "하드웨어 보안 영역" else "소프트웨어"
    }.getOrDefault("확인 불가")

    private fun sp(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun put(ctx: Context, name: String, value: String) {
        if (value.isEmpty()) { sp(ctx).edit().remove(name).apply(); return }
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key())
        val out = c.iv + c.doFinal(value.toByteArray(Charsets.UTF_8))
        sp(ctx).edit().putString(name, Base64.encodeToString(out, Base64.NO_WRAP)).apply()
    }

    fun get(ctx: Context, name: String): String {
        val b64 = sp(ctx).getString(name, null) ?: return ""
        return runCatching {
            val all = Base64.decode(b64, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all, 0, 12))
            String(c.doFinal(all, 12, all.size - 12), Charsets.UTF_8)
        }.getOrDefault("")
    }

    fun wipe(ctx: Context) = sp(ctx).edit().clear().apply()
}
