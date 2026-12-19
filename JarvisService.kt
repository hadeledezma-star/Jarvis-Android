package com.ledesma.jarvis

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.CalendarContract

class JarvisService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var avisoBateria = false
    private val avisados = HashSet<Long>()

    private val receptor = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            revisarBateria(i)
        }
    }

    private val ciclo = object : Runnable {
        override fun run() {
            revisarAgenda()
            handler.postDelayed(this, 60_000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        Voz.iniciar(this)

        val canal = "jarvis_canal"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(canal, "Jarvis activo", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, canal)
            .setContentTitle("Jarvis en línea")
            .setContentText("A sus órdenes, señor")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }

        val filtro = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receptor, filtro, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receptor, filtro)
        }
        handler.post(ciclo)
    }

    private fun revisarBateria(i: Intent) {
        val nivel = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val escala = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (nivel < 0 || escala <= 0) return
        val pct = nivel * 100 / escala
        val estado = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val cargando = estado == BatteryManager.BATTERY_STATUS_CHARGING || estado == BatteryManager.BATTERY_STATUS_FULL
        if (!cargando && pct <= 20 && !avisoBateria) {
            avisoBateria = true
            Voz.decir("Señor, la batería está en $pct por ciento. Le sugiero conectar el cargador.")
        }
        if (cargando || pct >= 40) avisoBateria = false
    }

    private fun revisarAgenda() {
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return
        try {
            val ahora = System.currentTimeMillis()
            val b = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(b, ahora)
            ContentUris.appendId(b, ahora + 10 * 60 * 1000L)
            val c = contentResolver.query(
                b.build(),
                arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN),
                null, null, null
            )
            c?.use {
                while (it.moveToNext()) {
                    val id = it.getLong(0)
                    val titulo = it.getString(1) ?: "una reunión"
                    val inicio = it.getLong(2)
                    val clave = id * 31 + inicio
                    if (inicio > ahora && avisados.add(clave)) {
                        val minutos = ((inicio - ahora) / 60000).toInt() + 1
                        Voz.decir("Señor, tiene $titulo en $minutos minutos.")
                    }
                }
            }
        } catch (e: Exception) {
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(ciclo)
        try { unregisterReceiver(receptor) } catch (e: Exception) {}
        super.onDestroy()
    }
}
