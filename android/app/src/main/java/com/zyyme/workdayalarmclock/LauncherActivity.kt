package com.zyyme.workdayalarmclock

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * 应用启动入口（桌面图标 / 系统拉起）：
 * 默认直接进入全屏时钟（手机、音箱、电视一致），不再先进入调试日志页。
 * 无屏设备或带外部播放链接时走 MainActivity。
 */
class LauncherActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MeSettings.ensureFlagsLoaded(this)
        MeSettings.applyClockTheme(this)

        val amUrl = intent?.dataString
        if (MeService.me == null) {
            startService(Intent(this, MeService::class.java))
        }

        val noScreen = MeSettings.isEnabled(this, MeSettings.KEY_NO_SCREEN)
        val target = if (amUrl != null || noScreen) {
            Intent(this, MainActivity::class.java).apply {
                if (amUrl != null) data = intent.data
            }
        } else {
            MeSettings.createClockIntent(this).apply {
                putExtra("clockMode", true)
                if (intent?.getBooleanExtra("openControlCenter", false) == true) {
                    putExtra("openControlCenter", true)
                }
                if (intent?.getBooleanExtra("openCountdown", false) == true) {
                    putExtra("openCountdown", true)
                }
            }
        }
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(target)
        } catch (_: Exception) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
    }
}
