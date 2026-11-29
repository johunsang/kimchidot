package com.kekestudio.kimchi

import android.Manifest
import android.app.AlertDialog
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast

class DialActivity : Activity() {
    private val telecom get() = getSystemService(TelecomManager::class.java)
    private lateinit var role: Button
    private lateinit var number: EditText
    private var pendingNumber: String? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(36, 96, 36, 36) }
        role = Button(this).apply { setOnClickListener { chooseDefault() } }
        box.addView(role)
        number = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_PHONE
            hint = "전화번호"
            setSingleLine()
            setText(state?.getString("number") ?: intent.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart.orEmpty())
        }
        box.addView(number)
        box.addView(Button(this).apply { text = "전화 걸기"; setOnClickListener { dial() } })
        box.addView(Button(this).apply { text = "지정 번호 자동 수신 설정"; setOnClickListener { autoAnswerSetting() } })
        setContentView(box)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("number", number.text.toString())
    }

    override fun onResume() {
        super.onResume()
        role.text = if (telecom?.defaultDialerPackage == packageName) "기본 전화 앱 관리" else "김치닷을 기본 전화 앱으로 선택"
    }

    private fun autoAnswerSetting() {
        val prefs = getSharedPreferences("phone_auto_answer", MODE_PRIVATE)
        val field = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_PHONE
            hint = "받을 전화번호"
            setText(prefs.getString("number", ""))
        }
        val dialog = AlertDialog.Builder(this).setTitle("지정 번호 자동 수신")
            .setMessage("이 번호가 화면에 표시된 수신 전화만 5초 뒤에 받습니다. 기본 전화 앱으로 선택한 동안 작동합니다.")
            .setView(field).setPositiveButton("저장", null)
            .setNeutralButton("자동 수신 끄기") { _, _ -> prefs.edit().remove("number").apply(); message("자동 수신을 껐어요.") }
            .setNegativeButton("취소", null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val value = PhoneNumberUtils.stripSeparators(field.text.toString().trim())
            if (!value.matches(Regex("[+]?[0-9]{7,15}"))) field.error = "전체 전화번호를 입력해 주세요."
            else {
                prefs.edit().putString("number", value).apply()
                message("지정한 번호만 자동으로 받습니다.")
                dialog.dismiss()
            }
        }
    }

    private fun chooseDefault() {
        val intent = when {
            telecom?.defaultDialerPackage == packageName -> Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            Build.VERSION.SDK_INT >= 29 -> {
                val manager = getSystemService(RoleManager::class.java)
                if (!manager.isRoleAvailable(RoleManager.ROLE_DIALER)) { message("이 기기는 기본 전화 앱 선택을 지원하지 않아요."); return }
                manager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
            }
            else -> Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
        }
        runCatching { startActivityForResult(intent, 1) }.onFailure { message("기본 앱 설정을 열 수 없어요.") }
    }

    private fun dial() {
        val value = PhoneNumberUtils.stripSeparators(number.text.toString().trim())
        if (value.isEmpty() || !value.matches(Regex("[+0-9*#,;]+"))) { number.error = "전화번호를 확인해 주세요."; return }
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            pendingNumber = value
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), 2)
        } else place(value)
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, grants: IntArray) {
        super.onRequestPermissionsResult(code, permissions, grants)
        if (code != 2) return
        val value = pendingNumber
        pendingNumber = null
        if (value != null && grants.firstOrNull() == PackageManager.PERMISSION_GRANTED) place(value)
        else message("전화 걸기 권한이 필요해요.")
    }

    private fun place(value: String) {
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            message("전화 걸기 권한이 필요해요.")
            return
        }
        runCatching { requireNotNull(telecom).placeCall(Uri.fromParts("tel", value, null), Bundle()) }
            .onFailure { message("이 기기에서 전화를 걸 수 없어요.") }
    }
    private fun message(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
