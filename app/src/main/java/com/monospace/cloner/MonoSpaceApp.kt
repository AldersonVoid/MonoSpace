package com.monospace.cloner

import android.app.Application
import android.content.Context
import android.util.Log
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.app.configuration.ClientConfiguration

class MonoSpaceApp : Application() {

    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        if (base == null) return

        runCatching { BlackBoxCore.get().closeCodeInit() }
            .onFailure { Log.e(TAG, "closeCodeInit failed: ${it.message}") }

        runCatching { BlackBoxCore.get().onBeforeMainApplicationAttach(this, base) }
            .onFailure { Log.e(TAG, "onBeforeMainApplicationAttach failed: ${it.message}") }

        runCatching {
            BlackBoxCore.get().doAttachBaseContext(
                base,
                object : ClientConfiguration() {
                    override fun getHostPackageName(): String = base.packageName
                    override fun isHideRoot(): Boolean = false
                    override fun isEnableDaemonService(): Boolean = false
                    override fun getLogSenderChatId(): String = ""
                }
            )
        }.onFailure { Log.e(TAG, "doAttachBaseContext failed: ${it.message}") }

        runCatching { BlackBoxCore.get().onAfterMainApplicationAttach(this, base) }
            .onFailure { Log.e(TAG, "onAfterMainApplicationAttach failed: ${it.message}") }
    }

    override fun onCreate() {
        super.onCreate()
        runCatching { BlackBoxCore.get().doCreate() }
            .onFailure { Log.e(TAG, "doCreate failed: ${it.message}") }
    }

    companion object {
        private const val TAG = "MonoSpaceApp"
    }
}
