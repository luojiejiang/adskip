package com.example.adskip

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager as AndroidXPreferenceManager

/**
 * 开屏广告自动跳过服务。
 *
 * 原理：监听窗口状态变化事件，在当前窗口的控件树里查找文本/描述匹配的“跳过”按钮并点击。
 * 这是模拟点击，不是删除广告；不会读取屏幕内容之外的数据，也不联网。
 */
class AdSkipService : AccessibilityService() {

    companion object {
        private const val TAG = "AdSkipService"
        private const val KEY_SKIP_COUNT = "skip_count"
        private const val KEY_WHITELIST = "whitelist"
        const val KEY_SKIP_ENABLED = "skip_enabled"
        const val ACTION_DISABLE_SELF = "com.example.adskip.DISABLE_SELF"

        // 命中即点击的关键词（按优先级从高到低）
        private val SKIP_KEYWORDS = listOf(
            "跳过广告", "跳过", "关闭广告", "关闭", "立即进入", "进入应用",
            "skip ad", "skip", "close ad", "close"
        )

        // 明确排除的控件文本：避免误点“关闭”后把整个 App 关掉之外的危险操作
        private val EXCLUDE_KEYWORDS = listOf("关闭程序", "退出应用")

        @Volatile
        var isRunning = false
            private set

        /** 供 UI 读取的跳过计数（进程内缓存） */
        @Volatile
        var skipCount: Int = 0
            private set

        /** 供 UI 重置计数 */
        fun resetCount() { skipCount = 0 }
    }

    private lateinit var prefs: SharedPreferences
    private var lastClickTime = 0L
    private var lastClickPackage = ""

    private val disableSelfReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_DISABLE_SELF) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                disableSelf()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = AndroidXPreferenceManager.getDefaultSharedPreferences(this)
        skipCount = prefs.getInt(KEY_SKIP_COUNT, 0)
        ContextCompat.registerReceiver(
            this,
            disableSelfReceiver,
            IntentFilter(ACTION_DISABLE_SELF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        // 事件类型、flags、canRetrieveWindowContent 等均来自 XML 配置，
        // 不要用 new AccessibilityServiceInfo() 覆盖 serviceInfo——那会丢掉
        // FLAG_RETRIEVE_INTERACTIVE_WINDOWS，导致 rootInActiveWindow 返回 null。
        Log.i(TAG, "AdSkipService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        // 一键开关关闭时，服务保持授权但不做任何点击
        if (!prefs.getBoolean(KEY_SKIP_ENABLED, true)) return
        // 只处理窗口状态变化（新 Activity/广告出现），避免频繁全树遍历耗电
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val packageName = event.packageName?.toString() ?: return
        if (isWhitelisted(packageName)) return

        // 防抖：同一包名 600ms 内只点一次
        val now = System.currentTimeMillis()
        if (now - lastClickTime < 600 && packageName == lastClickPackage) return

        val root = rootInActiveWindow ?: return
        try {
            val skipNode = findSkipNode(root) ?: return
            if (skipNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                lastClickTime = now
                lastClickPackage = packageName
                skipCount++
                prefs.edit().putInt(KEY_SKIP_COUNT, skipCount).apply()
                Log.i(TAG, "Skipped ad in $packageName, total=$skipCount")
            }
        } finally {
            root.recycle()
        }
    }

    /** 深度优先遍历控件树，找到文本/内容描述匹配“跳过”的可点击控件 */
    private fun findSkipNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null

        val text = node.text?.toString().orEmpty()
        val desc = node.contentDescription?.toString().orEmpty()
        val candidate = "$text $desc"

        if (node.isClickable && isSkipText(candidate)) {
            return node
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findSkipNode(child)
            if (found != null) return found
        }
        return null
    }

    private fun isSkipText(s: String): Boolean {
        val lower = s.trim().lowercase()
        if (EXCLUDE_KEYWORDS.any { lower.contains(it) }) return false
        // 优先匹配中文长关键词，再匹配短的，避免把“关闭程序”之类误判
        return SKIP_KEYWORDS.any { lower.contains(it) }
    }

    private fun isWhitelisted(packageName: String): Boolean {
        val set = prefs.getStringSet(KEY_WHITELIST, emptySet()) ?: emptySet()
        return set.contains(packageName)
    }

    override fun onInterrupt() {
        Log.i(TAG, "AdSkipService interrupted")
    }

    override fun onDestroy() {
        isRunning = false
        try {
            unregisterReceiver(disableSelfReceiver)
        } catch (_: Exception) {}
        super.onDestroy()
    }
}
package com.example.adskip

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.preference.PreferenceManager as AndroidXPreferenceManager

/**
 * 开屏广告自动跳过服务。
 *
 * 原理：监听窗口状态变化事件，在当前窗口的控件树里查找文本/描述匹配的“跳过”按钮并点击。
 * 这是模拟点击，不是删除广告；不会读取屏幕内容之外的数据，也不联网。
 */
class AdSkipService : AccessibilityService() {

    companion object {
        private const val TAG = "AdSkipService"
        private const val KEY_SKIP_COUNT = "skip_count"
        private const val KEY_WHITELIST = "whitelist"

        // 命中即点击的关键词（按优先级从高到低）
        private val SKIP_KEYWORDS = listOf(
            "跳过广告", "跳过", "关闭广告", "关闭", "立即进入", "进入应用",
            "skip ad", "skip", "close ad", "close"
        )

        // 明确排除的控件文本：避免误点“关闭”后把整个 App 关掉之外的危险操作
        private val EXCLUDE_KEYWORDS = listOf("关闭程序", "退出应用")

        @Volatile
        var isRunning = false
            private set

        /** 供 UI 读取的跳过计数（进程内缓存） */
        @Volatile
        var skipCount: Int = 0
            private set

        /** 供 UI 重置计数 */
        fun resetCount() { skipCount = 0 }
    }

    private lateinit var prefs: SharedPreferences
    private var lastClickTime = 0L
    private var lastClickPackage = ""

    override fun onCreate() {
        super.onCreate()
        prefs = AndroidXPreferenceManager.getDefaultSharedPreferences(this)
        skipCount = prefs.getInt(KEY_SKIP_COUNT, 0)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        // 事件类型、flags、canRetrieveWindowContent 等均来自 XML 配置，
        // 不要用 new AccessibilityServiceInfo() 覆盖 serviceInfo——那会丢掉
        // FLAG_RETRIEVE_INTERACTIVE_WINDOWS，导致 rootInActiveWindow 返回 null。
        Log.i(TAG, "AdSkipService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        // 只处理窗口状态变化（新 Activity/广告出现），避免频繁全树遍历耗电
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val packageName = event.packageName?.toString() ?: return
        if (isWhitelisted(packageName)) return

        // 防抖：同一包名 600ms 内只点一次
        val now = System.currentTimeMillis()
        if (now - lastClickTime < 600 && packageName == lastClickPackage) return

        val root = rootInActiveWindow ?: return
        try {
            val skipNode = findSkipNode(root) ?: return
            if (skipNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                lastClickTime = now
                lastClickPackage = packageName
                skipCount++
                prefs.edit().putInt(KEY_SKIP_COUNT, skipCount).apply()
                Log.i(TAG, "Skipped ad in $packageName, total=$skipCount")
            }
        } finally {
            root.recycle()
        }
    }

    /** 深度优先遍历控件树，找到文本/内容描述匹配“跳过”的可点击控件 */
    private fun findSkipNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null

        val text = node.text?.toString().orEmpty()
        val desc = node.contentDescription?.toString().orEmpty()
        val candidate = "$text $desc"

        if (node.isClickable && isSkipText(candidate)) {
            return node
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findSkipNode(child)
            if (found != null) return found
        }
        return null
    }

    private fun isSkipText(s: String): Boolean {
        val lower = s.trim().lowercase()
        if (EXCLUDE_KEYWORDS.any { lower.contains(it) }) return false
        // 优先匹配中文长关键词，再匹配短的，避免把“关闭程序”之类误判
        return SKIP_KEYWORDS.any { lower.contains(it) }
    }

    private fun isWhitelisted(packageName: String): Boolean {
        val set = prefs.getStringSet(KEY_WHITELIST, emptySet()) ?: emptySet()
        return set.contains(packageName)
    }

    override fun onInterrupt() {
        Log.i(TAG, "AdSkipService interrupted")
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }
}
