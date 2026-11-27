package com.example.adskip

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 开机自启接收器：重新触发无障碍服务的绑定。
 * 说明：无障碍服务本身由系统保活；此接收器仅作兜底，提示用户服务可能需要重新授权。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Intent.ACTION_BOOT_COMPLETED == intent.action) {
            // 无障碍服务会由系统在重启后自动恢复；这里不做额外操作。
            // 如某些 ROM 不自动恢复，用户打开本 App 即可看到状态并重新授权。
        }
    }
}
