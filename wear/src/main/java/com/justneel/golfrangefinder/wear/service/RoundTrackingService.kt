package com.justneel.golfrangefinder.wear.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.justneel.golfrangefinder.wear.MainActivity
import com.justneel.golfrangefinder.wear.data.exercise.HealthServicesExerciseRecorder
import com.justneel.golfrangefinder.wear.R

/**
 * Keeps the app running while a round is in progress, so GPS and the swing sensor keep working with the
 * screen off. The ongoing activity puts a shortcut back to the round on the watch face.
 *
 * The service holds no round data. [com.justneel.golfrangefinder.wear.round.session.RoundSession] does.
 */
class RoundTrackingService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        try {
            // The health type is allowed only with a body sensor permission, and without it the service wouldn't start at all.
            val health = HealthServicesExerciseRecorder.permissions.any { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
            val types = ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or (if (health) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0)
            startForeground(NOTIFICATION_ID, buildNotification(), types)
        } catch (e: SecurityException) {
            // A location service can't start without location permission. The round still works while the app is on screen.
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.round_in_progress), NotificationManager.IMPORTANCE_LOW),
        )
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.round_in_progress))
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setOngoing(true)
            .setContentIntent(openApp)
        OngoingActivity.Builder(applicationContext, NOTIFICATION_ID, builder)
            .setStaticIcon(R.mipmap.ic_launcher)
            .setTouchIntent(openApp)
            .setStatus(Status.Builder().addTemplate(getString(R.string.round_in_progress)).build())
            .build()
            .apply(applicationContext)
        return builder.build()
    }

    companion object {
        private const val CHANNEL_ID = "round"
        private const val NOTIFICATION_ID = 1

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, RoundTrackingService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RoundTrackingService::class.java))
        }
    }
}
