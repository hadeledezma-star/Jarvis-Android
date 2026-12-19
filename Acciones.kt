package com.ledesma.jarvis

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import android.telephony.SmsManager
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

object Acciones {

    fun manejar(a: Activity, j: JSONObject, avisar: (String) -> Unit) {
        when (j.optString("tipo")) {
            "sms" -> {
                val contacto = j.optString("contacto")
                val mensaje = j.optString("mensaje")
                confirmar(a, "¿Envío este mensaje a $contacto?\n\n$mensaje") {
                    avisar(enviarSms(a, contacto, mensaje))
                }
            }
            "llamar" -> {
                val contacto = j.optString("contacto")
                confirmar(a, "¿Llamo a $contacto?") { avisar(llamar(a, contacto)) }
            }
            "agenda" -> avisar(agendar(a, j.optString("titulo"), j.optString("inicio"), j.optInt("duracion_min", 60)))
            "brillo" -> avisar(brillo(a, j.optInt("nivel", 50)))
            "abrir" -> avisar(abrir(a, j.optString("app")))
            else -> avisar("No reconozco esa orden, señor.")
        }
    }

    private fun confirmar(a: Activity, texto: String, si: () -> Unit) {
        AlertDialog.Builder(a)
            .setTitle("Jarvis")
            .setMessage(texto)
            .setPositiveButton("Confirmar") { _, _ -> si() }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun tiene(a: Activity, permiso: String): Boolean =
        a.checkSelfPermission(permiso) == PackageManager.PERMISSION_GRANTED

    private fun buscarNumero(a: Activity, nombre: String): String? {
        if (Regex("^[+0-9 ]{7,}$").matches(nombre.trim())) return nombre.trim()
        if (!tiene(a, Manifest.permission.READ_CONTACTS)) return null
        val c = a.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
            arrayOf("%$nombre%"),
            null
        ) ?: return null
        c.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun enviarSms(a: Activity, contacto: String, mensaje: String): String {
        if (!tiene(a, Manifest.permission.SEND_SMS)) return "Me falta el permiso de SMS, señor."
        val numero = buscarNumero(a, contacto) ?: return "No encontré a $contacto en sus contactos, señor."
        return try {
            val sm = if (Build.VERSION.SDK_INT >= 31) a.getSystemService(SmsManager::class.java) else SmsManager.getDefault()
            sm.sendMultipartTextMessage(numero, null, sm.divideMessage(mensaje), null, null)
            "Mensaje enviado a $contacto, señor."
        } catch (e: Exception) {
            "No pude enviar el mensaje, señor."
        }
    }

    private fun llamar(a: Activity, contacto: String): String {
        if (!tiene(a, Manifest.permission.CALL_PHONE)) return "Me falta el permiso de llamadas, señor."
        val numero = buscarNumero(a, contacto) ?: return "No encontré a $contacto en sus contactos, señor."
        return try {
            a.startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(numero))))
            "Llamando a $contacto."
        } catch (e: Exception) {
            "No pude hacer la llamada, señor."
        }
    }

    private fun agendar(a: Activity, titulo: String, inicio: String, minutos: Int): String {
        val fecha = try {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).parse(inicio)
        } catch (e: Exception) {
            null
        } ?: return "No entendí la fecha, señor. ¿Puede repetirla?"
        val ini = fecha.time
        return try {
            val i = Intent(Intent.ACTION_INSERT)
                .setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE, titulo)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, ini)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, ini + minutos * 60000L)
            a.startActivity(i)
            "Abrí su agenda con el evento listo, señor. Solo falta que lo guarde."
        } catch (e: Exception) {
            "No pude abrir la agenda, señor."
        }
    }

    private fun brillo(a: Activity, nivel: Int): String {
        if (!Settings.System.canWrite(a)) {
            a.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + a.packageName)))
            return "Necesito permiso para modificar los ajustes, señor. Concédalo y repita la orden."
        }
        val v = nivel.coerceIn(0, 100) * 255 / 100
        Settings.System.putInt(a.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(a.contentResolver, Settings.System.SCREEN_BRIGHTNESS, v)
        return "Brillo al $nivel por ciento, señor."
    }

    private fun abrir(a: Activity, app: String): String {
        val pm = a.packageManager
        val lanzador = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val encontrada = pm.queryIntentActivities(lanzador, 0).firstOrNull {
            it.loadLabel(pm).toString().contains(app, ignoreCase = true)
        } ?: return "No encontré la aplicación $app, señor."
        val intent = pm.getLaunchIntentForPackage(encontrada.activityInfo.packageName)
            ?: return "No pude abrir $app, señor."
        a.startActivity(intent)
        return "Abriendo $app."
    }
}
