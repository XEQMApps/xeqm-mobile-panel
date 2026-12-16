package com.xeqm.panel

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.xeqm.panel.data.ServerStore
import com.xeqm.panel.ui.App
import com.xeqm.panel.ui.MainViewModel
import com.xeqm.panel.work.CheckWorker

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        CheckWorker.createChannel(this)
        CheckWorker.schedule(this, ServerStore(this).backgroundChecks)
        if (savedInstanceState == null) takeLink(intent)   // not again after turning the phone
        setContent { App(vm) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeLink(intent)
    }

    /** A pairing link opened from the phone's camera: ask the user to confirm it. */
    private fun takeLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "xeqmpanel") vm.pendingLink = data.toString()
    }
}
