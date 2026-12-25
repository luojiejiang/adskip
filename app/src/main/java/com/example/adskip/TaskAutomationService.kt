package com.example.adskip

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import androidx.preference.PreferenceManager
import kotlin.random.Random

/**
 * 每日自动任务助手（方案 A）。
 *
 * 流程：在支付宝任务页只点第一个“去完成”，之后根据目标页面执行：
 * 1) 出现“完成任务后返回领积分”时点它返回；
 * 2) 进入浏览页时随机点一个商品，浏览 15 秒后返回；
 * 3) 进入蚂蚁森林时领完所有能量再返回；
 * 4) 其他页面随机等待后返回。
 * 回到支付宝后点“开心收下”并停止。每天只能启动一次。
 */
class TaskAutomationService : AccessibilityService() {

    companion object {
        const val TAG = "TaskAutomationService"
        const val ACTION_AUTO_FINISHED = "com.example.adskip.AUTO_FINISHED"
        const val KEY_AUTO_ENABLED = "auto_task_enabled"
        const val KEY_LAST_RUN_DATE = "auto_task_last_date"
        const val ALIPAY_PKG = "com.eg.android.AlipayGphone"
        const val MAX_RUNTIME_MS = 180_000L
    }

    private lateinit var prefs: SharedPreferences
    private val handler = Handler(Looper.getMainLooper())
    private var running = false
    private var startedAt = 0L
    private var actionScheduled = false
    private var backScheduled = false
    private var firstTaskClicked = false
    private var forestBackDone = false
    private var browseDone = false

    override fun onCreate() {
        super.onCreate()
        prefs = PreferenceManager.getDefaultSharedPreferences(this)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "task service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        if (!prefs.getBoolean(KEY_AUTO_ENABLED, false)) return

        if (!running) {
            running = true
            startedAt = System.currentTimeMillis()
            toast("自动任务已启动")
        }
        if (System.currentTimeMillis() - startedAt > MAX_RUNTIME_MS) {
            finish("超时，已自动停止")
            return
        }

        val root = rootInActiveWindow ?: return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName) return

        val allText = collectText(root)

        // 倒计时结束后的“完成任务后返回领积分”
        if (allText.contains(RETURN_LABEL) && !actionScheduled &&
            findAndClick(root, listOf(RETURN_LABEL)) {
                toast("已点击返回领积分")
            }
        ) return

        // 蚂蚁森林：先把能量领完，再退出
        if (allText.contains("蚂蚁森林") || findEnergy(root) != null) {
            handleForest(root, allText)
            return
        }

        if (pkg == ALIPAY_PKG) {
            // 回到支付宝后只领奖，不再点第二个“去完成”
            if (!actionScheduled && findAndClick(root, CLAIM_KEYWORDS) { finish("任务完成，已停止") }) return
            if (!firstTaskClicked && !actionScheduled) {
                findAndClick(root, TASK_KEYWORDS) {
                    firstTaskClicked = true
                    toast("已点击第一个去完成")
                }
            }
            return
        }

        // 其他 App：浏览页 / 默认随机等待后返回
        if (isBrowsePage(pkg, allText)) {
            handleBrowse(root)
        } else {
            scheduleBack()
        }
    }

    private fun handleForest(root: AccessibilityNodeInfo, allText: String) {
        val energy = findEnergy(root)
        if (energy != null && !actionScheduled) {
            clickNode(energy) { toast("收取一份能量") }
            return
        }
        if (allText.contains("蚂蚁森林") && !forestBackDone && !backScheduled) {
            forestBackDone = true
            handler.postDelayed({
                if (prefs.getBoolean(KEY_AUTO_ENABLED, false)) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    toast("能量已领完，已退出蚂蚁森林")
                }
            }, 600 + Random.nextLong(0, 900))
        }
    }

    private fun handleBrowse(root: AccessibilityNodeInfo) {
        if (browseDone || actionScheduled) return
        val product = findRandomProduct(root) ?: run {
            scheduleBack()
            return
        }
        browseDone = true
        clickNode(product) {
            toast("已进入商品浏览，15 秒后返回")
            handler.postDelayed({
                if (prefs.getBoolean(KEY_AUTO_ENABLED, false)) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    toast("浏览完成，已返回")
                }
            }, 15_000L)
        }
    }

    private fun scheduleBack() {
        if (backScheduled || actionScheduled) return
        backScheduled = true
        val delay = 8_000L + Random.nextLong(0, 12_000L)
        handler.postDelayed({
            backScheduled = false
            if (prefs.getBoolean(KEY_AUTO_ENABLED, false)) {
                performGlobalAction(GLOBAL_ACTION_BACK)
                toast("已返回，等待领奖")
            }
        }, delay)
    }

    private fun findAndClick(root: AccessibilityNodeInfo, keywords: List<String>, after: () -> Unit): Boolean {
        if (actionScheduled) return false
        val node = findNode(root, keywords) ?: return false
        if (!node.isEnabled) return false
        clickNode(node, after)
        return true
    }

    private fun clickNode(node: AccessibilityNodeInfo, after: () -> Unit) {
        if (actionScheduled) return
        actionScheduled = true
        val delay = 500L + Random.nextLong(0, 1_500L)
        handler.postDelayed({
            actionScheduled = false
            if (!prefs.getBoolean(KEY_AUTO_ENABLED, false)) return@postDelayed
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            after()
        }, delay)
    }

    private fun findNode(node: AccessibilityNodeInfo?, keywords: List<String>): AccessibilityNodeInfo? {
        if (node == null) return null
        val text = (node.text?.toString().orEmpty() + " " + node.contentDescription?.toString().orEmpty()).trim()
        if (SKIP_KEYWORDS.any { text.contains(it) }) return null
        if (node.isClickable && keywords.any { text.contains(it) }) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findNode(child, keywords)
            if (found != null) return found
        }
        return null
    }

    private fun findEnergy(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        val text = (node.text?.toString().orEmpty() + " " + node.contentDescription?.toString().orEmpty()).trim()
        if (node.isClickable && text.contains("能量") &&
            (text.contains("收取") || text.contains("收集"))
        ) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findEnergy(child)
            if (found != null) return found
        }
        return null
    }

    private fun findRandomProduct(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        collectClickables(node, candidates)
        if (candidates.isEmpty()) return null
        return candidates[Random.nextInt(candidates.size)]
    }

    private fun collectClickables(node: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>) {
        val text = (node.text?.toString().orEmpty() + " " + node.contentDescription?.toString().orEmpty()).trim()
        if (node.isClickable && text.length >= 4 && NAV_KEYWORDS.none { text.contains(it) }) {
            out.add(node)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectClickables(child, out)
        }
    }

    private fun collectText(node: AccessibilityNodeInfo): String {
        val sb = StringBuilder()
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null) return
            sb.append(n.text?.toString().orEmpty()).append(' ')
            sb.append(n.contentDescription?.toString().orEmpty()).append(' ')
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(node)
        return sb.toString()
    }

    private fun isBrowsePage(pkg: String, allText: String): Boolean =
        pkg == TAOBAO_PKG || allText.contains("淘宝") || allText.contains("商品浏览")

    private fun finish(msg: String) {
        running = false
        actionScheduled = false
        backScheduled = false
        handler.removeCallbacksAndMessages(null)
        prefs.edit().putBoolean(KEY_AUTO_ENABLED, false).apply()
        sendBroadcast(Intent(ACTION_AUTO_FINISHED).setPackage(packageName))
        toast(msg)
    }

    private fun toast(msg: String) {
        handler.post { Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show() }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private companion object {
        const val TAOBAO_PKG = "com.taobao.taobao"
        const val RETURN_LABEL = "完成任务后返回领积分"
        val TASK_KEYWORDS = listOf("去完成")
        val CLAIM_KEYWORDS = listOf("开心收下", "领取成功")
        val SKIP_KEYWORDS = listOf("领水滴", "领取水滴", "水滴")
        val NAV_KEYWORDS = listOf("首页", "搜索", "我的淘宝", "购物车", "消息", "分类", "返回", "关闭", "取消")
    }
}
