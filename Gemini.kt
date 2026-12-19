package com.ledesma.jarvis

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Gemini {
    private const val MODELO = "gemini-4-hydrogen"
    private const val URL_API = "https://generativelanguage.googleapis.com/v1beta/interactions"

    private class Resp(val ok: Boolean, val texto: String, val codigo: Int)

    fun preguntar(ctx: Context, mensaje: String): String {
        if (Prefs.clave(ctx).isEmpty()) {
            return "Necesito su clave de Gemini para pensar, señor. Abra Ajustes y péguela."
        }
        var r = llamar(ctx, mensaje, true)
        if (!r.ok && r.codigo > 0 && Prefs.anterior(ctx).isNotEmpty()) {
            Prefs.setAnterior(ctx, "")
            r = llamar(ctx, mensaje, false)
        }
        return r.texto
    }

    private fun personalidad(ctx: Context): String {
        val apellido = Prefs.apellido(ctx)
        val ahora = SimpleDateFormat("EEEE d 'de' MMMM yyyy, HH:mm", Locale("es", "CO")).format(Date())
        return "Eres Jarvis, la inteligencia artificial del señor $apellido, creada por él. " +
            "Trátalo siempre de señor. Eres elegante, leal y eficiente, con un toque de humor sarcástico fino, como el Jarvis de Tony Stark. " +
            "Responde siempre en español y de forma breve, máximo 3 frases.\n" +
            "Fecha y hora actual: $ahora (hora de Colombia).\n" +
            "Si el señor pide una acción en su celular, responde primero con una frase breve y luego, en una línea nueva, " +
            "escribe ACCION: seguido de un JSON válido con una de estas formas:\n" +
            "{\"tipo\":\"sms\",\"contacto\":\"nombre\",\"mensaje\":\"texto\"}\n" +
            "{\"tipo\":\"llamar\",\"contacto\":\"nombre\"}\n" +
            "{\"tipo\":\"agenda\",\"titulo\":\"texto\",\"inicio\":\"AAAA-MM-DDTHH:MM\",\"duracion_min\":60}\n" +
            "{\"tipo\":\"brillo\",\"nivel\":30}\n" +
            "{\"tipo\":\"abrir\",\"app\":\"nombre de la app\"}\n" +
            "Los mensajes que envíes a otras personas deben empezar así: " +
            "Hola, soy Jarvis, la inteligencia artificial del señor $apellido, y me pidió escribirte esto: " +
            "y luego el mensaje.\n" +
            "Nunca inventes acciones fuera de esa lista."
    }

    private fun llamar(ctx: Context, mensaje: String, conMemoria: Boolean): Resp {
        try {
            val cuerpo = JSONObject()
            cuerpo.put("model", MODELO)
            cuerpo.put("input", mensaje)
            cuerpo.put("system_instruction", personalidad(ctx))
            val ant = Prefs.anterior(ctx)
            if (conMemoria && ant.isNotEmpty()) cuerpo.put("previous_interaction_id", ant)

            val con = URL(URL_API).openConnection() as HttpURLConnection
            con.requestMethod = "POST"
            con.connectTimeout = 20000
            con.readTimeout = 60000
            con.doOutput = true
            con.setRequestProperty("Content-Type", "application/json")
            con.setRequestProperty("x-goog-api-key", Prefs.clave(ctx))
            con.outputStream.use { it.write(cuerpo.toString().toByteArray(Charsets.UTF_8)) }

            val codigo = con.responseCode
            val flujo = if (codigo in 200..299) con.inputStream else con.errorStream
            val texto = flujo?.bufferedReader()?.use { it.readText() } ?: ""
            val json = try { JSONObject(texto) } catch (e: Exception) { JSONObject() }

            if (codigo !in 200..299) {
                val msg = json.optJSONObject("error")?.optString("message") ?: "Error $codigo"
                return Resp(false, "No pude responder, señor. $msg", codigo)
            }
            val id = json.optString("id")
            if (id.isNotEmpty()) Prefs.setAnterior(ctx, id)
            val t = extraer(json)
            return Resp(true, if (t.isEmpty()) "Recibí una respuesta que no supe leer, señor." else t, codigo)
        } catch (e: Exception) {
            return Resp(false, "No logro conectarme, señor. Revise su internet.", -1)
        }
    }

    private fun extraer(json: JSONObject): String {
        val directo = json.optString("output_text")
        if (directo.isNotEmpty()) return directo
        val pasos = json.optJSONArray("steps") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until pasos.length()) {
            val paso = pasos.optJSONObject(i) ?: continue
            if (!paso.optString("type").lowercase().contains("output")) continue
            val contenido = paso.optJSONArray("content") ?: continue
            for (j in 0 until contenido.length()) {
                val t = contenido.optJSONObject(j)?.optString("text") ?: ""
                if (t.isNotEmpty()) {
                    if (sb.isNotEmpty()) sb.append("\n")
                    sb.append(t)
                }
            }
        }
        return sb.toString()
    }
}
