package net.orderweb.lite.cloud

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import net.orderweb.lite.MainActivity
import net.orderweb.lite.OrderWebLiteApp
import net.orderweb.lite.R

/**
 * Foreground service that keeps the app process alive so the OrderWeb connection, pings,
 * heartbeat, pulls and printing carry on with the screen off. The sync itself lives in [CloudSync].
 */
class CloudSyncService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as OrderWebLiteApp
        if (!app.cloudSettings.settings.value.enabled) { stopSelf(); return START_NOT_STICKY }
        ensureChannel()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(app.cloudSync.status.value.connection), type)
        scope.coroutineContext[kotlinx.coroutines.Job]?.children?.forEach { it.cancel() }
        scope.launch {
            app.cloudSync.status.map { it.connection }.distinctUntilChanged().collect { c ->
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(c))
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(connection: Connection) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle("Online orders")
        .setContentText(connection.label)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(
            PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
        )
        .build()

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Online order connection", NotificationManager.IMPORTANCE_LOW),
            )
        }
    }

    companion object {
        private const val CHANNEL_ID = "cloud_sync"
        private const val NOTIFICATION_ID = 41

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, CloudSyncService::class.java)) }
                .onFailure { Log.w("CloudSync", "Could not start the sync service now: ${it.javaClass.simpleName}") }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CloudSyncService::class.java))
        }
    }
}

/** After a restart, resumes the connection if sync is on (the app object starts the sync on creation). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext as OrderWebLiteApp
        if (app.cloudSettings.settings.value.enabled) CloudSyncService.start(context)
    }
}
