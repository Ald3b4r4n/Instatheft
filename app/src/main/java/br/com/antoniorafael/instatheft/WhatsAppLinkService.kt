package br.com.antoniorafael.instatheft

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

/**
 * Mantém o processo do Instatheft ativo por alguns minutos enquanto o usuário sai do
 * WhatsApp Web para digitar o código de vinculação no WhatsApp.
 *
 * Sem isso, o Android (e principalmente as interfaces da Oppo/Realme/Xiaomi) congela o app em
 * segundo plano: a conexão do WhatsApp Web para de responder e o celular mostra
 * "Não foi possível conectar o dispositivo".
 */
class WhatsAppLinkService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val stop = Runnable { stopSelf() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = notification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        // shortService já tem limite do sistema (~3 min) no Android 14+; nas versões antigas, o nosso.
        handler.removeCallbacks(stop)
        handler.postDelayed(stop, KEEP_ALIVE_MILLIS)
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int) {
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(stop)
        super.onDestroy()
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.whatsapp_link_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, WhatsAppWebActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_link)
            .setContentTitle(getString(R.string.whatsapp_link_title))
            .setContentText(getString(R.string.whatsapp_link_text))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "whatsapp_link"
        private const val NOTIFICATION_ID = 4210
        private const val KEEP_ALIVE_MILLIS = 3 * 60_000L

        /** Inicia enquanto a tela ainda está visível (o Android barra iniciar em segundo plano). */
        fun start(context: Context): Result<Unit> = runCatching {
            context.startForegroundService(Intent(context, WhatsAppLinkService::class.java))
            Unit
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WhatsAppLinkService::class.java))
        }
    }
}
