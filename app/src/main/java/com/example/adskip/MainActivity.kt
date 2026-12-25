package com.example.adskip

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 主界面：服务开关、白名单管理、状态与说明。
 */
class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var countText: TextView
    private lateinit var skipSwitch: SwitchCompat
    private lateinit var whitelistText: TextView
    private lateinit var autoStatusText: TextView
    private lateinit var autoStartBtn: Button
    private lateinit var autoStopBtn: Button

    private lateinit var prefs: SharedPreferences

    private val autoFinishReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshAutoStatus()
            toast("自动任务已结束")
        }
    }

    companion object {
        private const val KEY_WHITELIST = "whitelist"
        private const val KEY_SKIP_COUNT = "skip_count"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = PreferenceManager.getDefaultSharedPreferences(this)

        statusText = findViewById(R.id.statusText)
        countText = findViewById(R.id.countText)
        skipSwitch = findViewById(R.id.skipSwitch)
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

        skipSwitch.setOnCheckedChangeListener { _, checked -> onSkipSwitchChanged(checked) }

        findViewById<Button>(R.id.revokeAuthBtn).setOnClickListener {
            if (!isAccessibilityEnabled()) {
                toast("系统授权本来就是关闭的")
                return@setOnClickListener
            }
            sendBroadcast(Intent(AdSkipService.ACTION_DISABLE_SELF)
                .setPackage(packageName))
            toast("已撤销系统授权，下次开启需重新授权")
            Handler(Looper.getMainLooper()).postDelayed({ refreshStatus() }, 600)
        }

        autoStatusText = findViewById(R.id.autoStatusText)
        autoStartBtn = findViewById(R.id.autoStartBtn)
        autoStopBtn = findViewById(R.id.autoStopBtn)
        autoStartBtn.setOnClickListener { startAutoTask() }
        autoStopBtn.setOnClickListener { stopAutoTask() }

        ContextCompat.registerReceiver(
            this,
            autoFinishReceiver,
            IntentFilter(TaskAutomationService.ACTION_AUTO_FINISHED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        refreshAutoStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        refreshWhitelist()
        refreshAutoStatus()
    }

    private fun refreshStatus() {
        val serviceOn = isAccessibilityEnabled()
        val enabled = serviceOn && prefs.getBoolean(AdSkipService.KEY_SKIP_ENABLED, true)
        skipSwitch.setOnCheckedChangeListener(null)
        skipSwitch.isChecked = enabled
        skipSwitch.setOnCheckedChangeListener { _, checked -> onSkipSwitchChanged(checked) }
        statusText.text = when {
            !serviceOn -> getString(R.string.status_off)
            !enabled -> getString(R.string.status_paused)
            else -> getString(R.string.status_on)
        }
        val count = prefs.getInt(KEY_SKIP_COUNT, 0)
        countText.text = getString(R.string.skip_count, count)
    }

    private fun onSkipSwitchChanged(checked: Boolean) {
        if (checked) {
            if (!isAccessibilityEnabled()) {
                // Android 强制要求用户在系统设置里手动授权一次，无法静默开启
                skipSwitch.setOnCheckedChangeListener(null)
                skipSwitch.isChecked = false
                skipSwitch.setOnCheckedChangeListener { _, c -> onSkipSwitchChanged(c) }
                toast("请在系统设置中打开「开屏广告自动跳过」")
                try {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } catch (e: Exception) {
                    toast("无法打开系统设置：${e.message}")
                }
            } else {
                prefs.edit().putBoolean(AdSkipService.KEY_SKIP_ENABLED, true).apply()
                toast("已开启开屏跳过")
                refreshStatus()
            }
        } else {
            prefs.edit().putBoolean(AdSkipService.KEY_SKIP_ENABLED, false).apply()
            toast("已关闭开屏跳过")
            refreshStatus()
        }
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

    private fun isTaskServiceEnabled(): Boolean {
        val expected = "$packageName/${TaskAutomationService::class.java.canonicalName}"
        return Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )?.split(':', ';')?.any { it.equals(expected, ignoreCase = true) } == true
    }

    private fun today(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

    private fun startAutoTask() {
        if (!isTaskServiceEnabled()) {
            toast("请先在无障碍设置里开启「自动任务助手」")
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        if (prefs.getString(TaskAutomationService.KEY_LAST_RUN_DATE, null) == today()) {
            toast("今天已经运行过，明天再来")
            refreshAutoStatus()
            return
        }
        prefs.edit()
            .putString(TaskAutomationService.KEY_LAST_RUN_DATE, today())
            .putBoolean(TaskAutomationService.KEY_AUTO_ENABLED, true)
            .apply()
        toast("已启动，请手动打开支付宝芭芭农场任务页")
        refreshAutoStatus()
    }

    private fun stopAutoTask() {
        prefs.edit().putBoolean(TaskAutomationService.KEY_AUTO_ENABLED, false).apply()
        toast("已停止")
        refreshAutoStatus()
    }

    private fun refreshAutoStatus() {
        autoStatusText.text = when {
            !isTaskServiceEnabled() -> getString(R.string.auto_status_no_service)
            prefs.getBoolean(TaskAutomationService.KEY_AUTO_ENABLED, false) ->
                getString(R.string.auto_status_running)
            prefs.getString(TaskAutomationService.KEY_LAST_RUN_DATE, null) == today() ->
                getString(R.string.auto_status_done)
            else -> getString(R.string.auto_status_ready)
        }
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(autoFinishReceiver)
        } catch (e: Exception) {}
        super.onDestroy()
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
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
