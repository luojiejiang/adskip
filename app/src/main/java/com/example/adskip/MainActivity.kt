package com.example.adskip

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.PreferenceManager

/**
 * 主界面：服务开关、白名单管理、状态与说明。
 */
class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var countText: TextView
    private lateinit var enableBtn: Button
    private lateinit var disableBtn: Button
    private lateinit var whitelistText: TextView

    private lateinit var prefs: SharedPreferences

    companion object {
        private const val KEY_WHITELIST = "whitelist"
        private const val KEY_SKIP_COUNT = "skip_count"
        private const val REQ_ENABLE_ACCESSIBILITY = 1
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = PreferenceManager.getDefaultSharedPreferences(this)

        statusText = findViewById(R.id.statusText)
        countText = findViewById(R.id.countText)
        enableBtn = findViewById(R.id.enableBtn)
        disableBtn = findViewById(R.id.disableBtn)
        whitelistText = findViewById(R.id.whitelistText)

        findViewById<Button>(R.id.addWhitelistBtn).setOnClickListener { showAppPicker() }
        findViewById<Button>(R.id.clearWhitelistBtn).setOnClickListener {
            prefs.edit().putStringSet(KEY_WHITELIST, emptySet()).apply()
            refreshWhitelist()
        }
        findViewById<Button>(R.id.howBtn).setOnClickListener { showHowItWorks() }
        findViewById<Button>(R.id.resetCountBtn).setOnClickListener {
            prefs.edit().putInt(KEY_SKIP_COUNT, 0).apply()
            AdSkipService.resetCount()
            refreshStatus()
        }

        enableBtn.setOnClickListener {
            if (isAccessibilityEnabled()) {
                toast("服务已开启")
            } else {
                try {
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    startActivityForResult(intent, REQ_ENABLE_ACCESSIBILITY)
                } catch (e: Exception) {
                    toast("无法打开系统设置：${e.message}")
                }
            }
        }
        disableBtn.setOnClickListener {
            if (isAccessibilityEnabled()) {
                toast("请到系统设置 → 无障碍 → 开屏广告自动跳过 中关闭")
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } else {
                toast("服务未开启")
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        refreshWhitelist()
    }

    private fun refreshStatus() {
        val enabled = isAccessibilityEnabled()
        statusText.text = if (enabled) getString(R.string.status_on) else getString(R.string.status_off)
        enableBtn.isEnabled = !enabled
        disableBtn.isEnabled = enabled
        val count = prefs.getInt(KEY_SKIP_COUNT, 0)
        countText.text = getString(R.string.skip_count, count)
    }

    private fun refreshWhitelist() {
        val set = prefs.getStringSet(KEY_WHITELIST, emptySet()) ?: emptySet()
        if (set.isEmpty()) {
            whitelistText.text = getString(R.string.no_whitelist)
        } else {
            whitelistText.text = set.joinToString("\n") { pkg ->
                // 尽量显示 App 名称，失败则显示包名
                try {
                    val appInfo = packageManager.getApplicationInfo(pkg, 0)
                    "${packageManager.getApplicationLabel(appInfo)}  ($pkg)"
                } catch (e: Exception) {
                    pkg
                }
            }
        }
    }

    /** 弹出已安装应用列表供用户选择加入白名单（排除本 App 自身和系统应用） */
    private fun showAppPicker() {
        val pm = packageManager
        val apps = pm.getInstalledApplications(0)
            .filter { it.packageName != packageName }
            .filter {
                try {
                    val info = pm.getApplicationInfo(it.packageName, 0)
                    (info.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0
                } catch (e: Exception) { false }
            }
            .sortedBy { pm.getApplicationLabel(it).toString() }

        if (apps.isEmpty()) {
            toast("没有可添加的应用")
            return
        }
        val names = apps.map { pm.getApplicationLabel(it).toString() }.toTypedArray()
        val current = HashSet(prefs.getStringSet(KEY_WHITELIST, emptySet()) ?: emptySet())

        AlertDialog.Builder(this)
            .setTitle("选择要加入白名单的 App（可多选）")
            .setMultiChoiceItems(names, null) { _, which, isChecked ->
                val pkg = apps[which].packageName
                if (isChecked) current.add(pkg) else current.remove(pkg)
            }
            .setPositiveButton("确定") { _, _ ->
                prefs.edit().putStringSet(KEY_WHITELIST, current.toSet()).apply()
                refreshWhitelist()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showHowItWorks() {
        AlertDialog.Builder(this)
            .setTitle(R.string.how_it_works)
            .setMessage(R.string.how_it_works_text)
            .setPositiveButton("知道了", null)
            .show()
    }

    /** 检测无障碍服务是否已开启 */
    private fun isAccessibilityEnabled(): Boolean {
        val expected = "$packageName/${AdSkipService::class.java.canonicalName}"
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        // 系统用 ':' 分隔多个服务，部分 ROM 也接受 ';'
        return enabled.split(':', ';').any { it.equals(expected, ignoreCase = true) }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
