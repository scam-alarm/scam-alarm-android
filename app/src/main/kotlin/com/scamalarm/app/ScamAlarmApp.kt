package com.scamalarm.app

import android.app.Application
import com.scamalarm.app.data.CleanupWorker
import com.scamalarm.app.rules.Rules
import com.scamalarm.app.rules.RulesCheckWorker
import com.scamalarm.app.rules.RulesConfig
import com.scamalarm.core.RulesPublicKey

class ScamAlarmApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Rules.init(this)
        CleanupWorker.schedule(this)
        // No key or no address: updates are off, so don't wake the phone for nothing.
        if (RulesConfig.BASE_URL != null && RulesPublicKey.BASE64 != null) RulesCheckWorker.schedule(this)
    }
}
