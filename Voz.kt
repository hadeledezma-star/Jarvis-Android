package com.ledesma.jarvis

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

object Voz {
    private var tts: TextToSpeech? = null
    private var listo = false
    private var pendiente: String? = null

    fun iniciar(ctx: Context) {
        if (tts != null) return
        tts = TextToSpeech(ctx.applicationContext) { estado ->
            val t = tts
            if (estado == TextToSpeech.SUCCESS && t != null) {
                val r = t.setLanguage(Locale("es", "CO"))
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    t.setLanguage(Locale("es"))
                }
                t.setPitch(0.9f)
                listo = true
                val p = pendiente
                if (p != null) {
                    t.speak(p, TextToSpeech.QUEUE_ADD, null, "jarvis")
                    pendiente = null
                }
            }
        }
    }

    fun decir(texto: String) {
        val t = tts
        if (listo && t != null) {
            t.speak(texto, TextToSpeech.QUEUE_ADD, null, "jarvis")
        } else {
            pendiente = texto
        }
    }

    fun callar() {
        tts?.stop()
    }
}
