package com.ledesma.jarvis

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class JarvisNotificationListener : NotificationListenerService() {

    private var ultimoTitulo = ""
    private var ultimoTiempo = 0L

    override fun onCreate() {
        super.onCreate()
        Voz.iniciar(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != "com.whatsapp" && sbn.packageName != "com.whatsapp.w4b") return
        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        val titulo = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        if (titulo == "WhatsApp") return
        val ahora = System.currentTimeMillis()
        if (titulo == ultimoTitulo && ahora - ultimoTiempo < 15000) return
        ultimoTitulo = titulo
        ultimoTiempo = ahora
        Voz.decir("Señor, le escribió $titulo.")
    }
}
