package com.bmo.companion

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class BmoForegroundService : Service() {

    companion object {
        private const val TAG = "BmoForegroundService"
        private const val CHANNEL_ID = "bmo_service_channel"
        private const val NOTIFICATION_ID = 1001

        fun hasConnectedDevicePermission(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
            val hasConnect = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
            val hasScan = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
            return hasConnect || hasScan
        }

        fun startService(context: Context): Boolean {
            if (!hasConnectedDevicePermission(context)) {
                Log.w(TAG, "Skip startService: BLUETOOTH_CONNECT/SCAN permission not granted yet")
                return false
            }
            return try {
                val intent = Intent(context, BmoForegroundService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start foreground service: ${e.message}")
                false
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, BmoForegroundService::class.java)
            context.stopService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!hasConnectedDevicePermission(this)) {
            Log.w(TAG, "Stopping service: missing connectedDevice runtime permission")
            stopSelf()
            return START_NOT_STICKY
        }

        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                0,
                it,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
            )
        }

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("BMO Companion Aktif")
            .setContentText("Menjaga koneksi Bluetooth & pemantauan notifikasi BMO tetap berjalan.")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .apply { if (pendingIntent != null) setContentIntent(pendingIntent) }
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            START_STICKY
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed cleanly: ${e.message}")
            stopSelf()
            START_NOT_STICKY
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Layanan Latar Belakang BMO",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notifikasi status agar aplikasi tetap memantau BMO saat di latar belakang."
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }
}
