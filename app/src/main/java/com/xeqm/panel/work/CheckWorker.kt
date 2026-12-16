package com.xeqm.panel.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.xeqm.panel.MainActivity
import com.xeqm.panel.R
import com.xeqm.panel.data.PanelClient
import com.xeqm.panel.data.PanelError
import com.xeqm.panel.data.ServerStore
import com.xeqm.panel.data.problems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Checks every paired server about every 15 minutes (Android's shortest interval) and notifies each new problem once:
 * a node down or stopped, a panel alert, or a server that cannot be reached. A problem that clears and comes back is
 * notified again.
 */
class CheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val store = ServerStore(applicationContext)
        if (!store.backgroundChecks) return@withContext Result.success()
        for (server in store.all()) {
            val now: Set<String> = try {
                PanelClient.fetchSummary(server).problems().toSet()
            } catch (e: PanelError) {
                setOf("Cannot reach the panel")
            }
            val new = now - store.lastProblems(server.id)
            if (new.isNotEmpty()) notify(applicationContext, server.id.hashCode(), server.name, new.sorted())
            store.setLastProblems(server.id, now)
        }
        Result.success()
    }

    companion object {
        private const val WORK = "check-servers"
        const val CHANNEL = "alerts"

        fun schedule(context: Context, on: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!on) {
                wm.cancelUniqueWork(WORK)
                return
            }
            val req = PeriodicWorkRequestBuilder<CheckWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun createChannel(context: Context) {
            val ch = NotificationChannel(CHANNEL, "Node alerts", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "A node is down or stopped, or a server cannot be reached"
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }

        fun notify(context: Context, id: Int, serverName: String, lines: List<String>) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
            val style = NotificationCompat.InboxStyle()
            lines.take(6).forEach { style.addLine(it) }
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(serverName)
                .setContentText(lines.first() + if (lines.size > 1) " (+${lines.size - 1} more)" else "")
                .setStyle(style)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            NotificationManagerCompat.from(context).notify(id, n)
        }
    }
}
