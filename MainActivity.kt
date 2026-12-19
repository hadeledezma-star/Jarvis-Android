package com.ledesma.jarvis

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.util.Calendar

class MainActivity : Activity() {

    private lateinit var registro: TextView
    private lateinit var scroll: ScrollView
    private lateinit var entrada: EditText
    private lateinit var estado: TextView
    private var reconocedor: SpeechRecognizer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Voz.iniciar(this)
        construirUI()
        pedirPermisos()
        startForegroundService(Intent(this, JarvisService::class.java))
        if (Prefs.clave(this).isEmpty()) {
            mostrar("Jarvis", "Bienvenido, señor. Necesito su clave de Gemini para pensar. Toque Ajustes y péguela.")
            pedirClave()
        } else {
            mostrar("Jarvis", saludo())
        }
    }

    private fun saludo(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val momento = if (h < 12) "Buenos días" else if (h < 19) "Buenas tardes" else "Buenas noches"
        return "$momento, señor. Todos los sistemas en línea. ¿En qué puedo servirle?"
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun boton(texto: String, alClick: () -> Unit): Button {
        val b = Button(this)
        b.text = texto
        b.setTextColor(Color.parseColor("#5FE3FF"))
        b.setBackgroundColor(Color.parseColor("#0D2433"))
        b.setOnClickListener { alClick() }
        return b
    }

    private fun construirUI() {
        val raiz = LinearLayout(this)
        raiz.orientation = LinearLayout.VERTICAL
        raiz.setBackgroundColor(Color.parseColor("#07131C"))
        raiz.setPadding(dp(16), dp(40), dp(16), dp(16))

        val titulo = TextView(this)
        titulo.text = "Jarvis"
        titulo.textSize = 26f
        titulo.setTextColor(Color.parseColor("#5FE3FF"))
        raiz.addView(titulo)

        estado = TextView(this)
        estado.text = "En línea"
        estado.setTextColor(Color.parseColor("#7FA6B8"))
        raiz.addView(estado)

        scroll = ScrollView(this)
        registro = TextView(this)
        registro.textSize = 16f
        registro.setTextColor(Color.parseColor("#D8F3FF"))
        registro.setPadding(0, dp(12), 0, dp(12))
        scroll.addView(registro)
        raiz.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val fila = LinearLayout(this)
        fila.orientation = LinearLayout.HORIZONTAL
        entrada = EditText(this)
        entrada.hint = "Escriba o toque el micrófono"
        entrada.setHintTextColor(Color.parseColor("#7FA6B8"))
        entrada.setTextColor(Color.parseColor("#D8F3FF"))
        entrada.inputType = InputType.TYPE_CLASS_TEXT
        fila.addView(entrada, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        fila.addView(boton("🎤") { escuchar() })
        fila.addView(boton("Enviar") {
            val t = entrada.text.toString().trim()
            if (t.isNotEmpty()) {
                entrada.setText("")
                enviar(t)
            }
        })
        raiz.addView(fila)

        raiz.addView(boton("Ajustes") { menuAjustes() })
        setContentView(raiz)
    }

    private fun mostrar(quien: String, texto: String) {
        registro.append("$quien: $texto\n\n")
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun avisar(texto: String) {
        mostrar("Jarvis", texto)
        Voz.decir(texto)
    }

    private fun enviar(texto: String) {
        mostrar("Usted", texto)
        Voz.callar()
        estado.text = "Pensando"
        Thread {
            val r = Gemini.preguntar(this, texto)
            runOnUiThread {
                estado.text = "En línea"
                procesar(r)
            }
        }.start()
    }

    private fun procesar(r: String) {
        val i = r.indexOf("ACCION:")
        val hablado = (if (i >= 0) r.substring(0, i) else r).trim()
        if (hablado.isNotEmpty()) avisar(hablado)
        if (i >= 0) {
            val resto = r.substring(i + 7)
            val a = resto.indexOf('{')
            val z = resto.lastIndexOf('}')
            if (a >= 0 && z > a) {
                try {
                    Acciones.manejar(this, JSONObject(resto.substring(a, z + 1))) { avisar(it) }
                } catch (e: Exception) {
                    avisar("No entendí la orden, señor.")
                }
            }
        }
    }

    /* ---------- Voz de entrada ---------- */
    private fun escuchar() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pedirPermisos()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            avisar("Este celular no tiene reconocimiento de voz, señor.")
            return
        }
        Voz.callar()
        reconocedor?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(this)
        reconocedor = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { estado.text = "Escuchando" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { estado.text = "En línea" }
            override fun onError(error: Int) {
                estado.text = "En línea"
                mostrar("Jarvis", "No pude oírlo, señor. Intente de nuevo.")
            }
            override fun onResults(results: Bundle?) {
                val lista = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val dicho = lista?.firstOrNull()
                if (!dicho.isNullOrEmpty()) enviar(dicho)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CO")
        r.startListening(i)
    }

    /* ---------- Permisos y ajustes ---------- */
    private fun pedirPermisos() {
        val todos = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.SEND_SMS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_CALENDAR,
            Manifest.permission.POST_NOTIFICATIONS
        )
        val faltan = todos.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (faltan.isNotEmpty()) requestPermissions(faltan.toTypedArray(), 1)
    }

    private fun pedirClave() {
        val campo = EditText(this)
        campo.hint = "Pegue su clave de Gemini"
        campo.setText(Prefs.clave(this))
        AlertDialog.Builder(this)
            .setTitle("Clave de Gemini")
            .setView(campo)
            .setPositiveButton("Guardar") { _, _ ->
                Prefs.setClave(this, campo.text.toString().trim())
                avisar("Clave guardada, señor.")
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun pedirApellido() {
        val campo = EditText(this)
        campo.setText(Prefs.apellido(this))
        AlertDialog.Builder(this)
            .setTitle("Apellido con el que lo nombra")
            .setView(campo)
            .setPositiveButton("Guardar") { _, _ ->
                val v = campo.text.toString().trim()
                if (v.isNotEmpty()) Prefs.setApellido(this, v)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun menuAjustes() {
        val opciones = arrayOf(
            "Clave de Gemini",
            "Apellido",
            "Activar avisos de WhatsApp",
            "Permiso para cambiar el brillo",
            "Borrar memoria de la conversación"
        )
        AlertDialog.Builder(this)
            .setTitle("Ajustes")
            .setItems(opciones) { _, cual ->
                when (cual) {
                    0 -> pedirClave()
                    1 -> pedirApellido()
                    2 -> startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
                    3 -> startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
                    4 -> {
                        Prefs.setAnterior(this, "")
                        avisar("Memoria borrada, señor.")
                    }
                }
            }
            .show()
    }

    override fun onDestroy() {
        reconocedor?.destroy()
        super.onDestroy()
    }
}
