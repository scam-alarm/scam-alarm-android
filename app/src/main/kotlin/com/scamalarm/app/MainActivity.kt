package com.scamalarm.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import com.scamalarm.core.RuleSet

/** Placeholder screen: proves the app links to :core. Real screens start in step 3. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val categories = RuleSet.loadBundled().categories.size
        setContent {
            Text("Scam Alarm (build step 1): $categories rule categories loaded")
        }
    }
}
