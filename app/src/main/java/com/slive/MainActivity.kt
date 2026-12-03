package com.slive

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.slive.core.sites.DouyuSite
import com.slive.core.sites.DouyinSite
import com.slive.ui.SliveApp
import com.slive.ui.theme.SliveTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        DouyuSite.appContext = applicationContext
        DouyinSite.appContext = applicationContext
        // 处理分享链接
        val sharedText = intent?.getStringExtra("shared_text")
        setContent {
            SliveTheme {
                SliveApp(initialLink = sharedText)
            }
        }
    }
}
