package com.ledesma.jarvis

import android.content.Context

object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    fun clave(c: Context): String = p(c).getString("clave", "") ?: ""
    fun setClave(c: Context, v: String) { p(c).edit().putString("clave", v).apply() }

    fun apellido(c: Context): String = p(c).getString("apellido", "Ledesma") ?: "Ledesma"
    fun setApellido(c: Context, v: String) { p(c).edit().putString("apellido", v).apply() }

    fun anterior(c: Context): String = p(c).getString("anterior", "") ?: ""
    fun setAnterior(c: Context, v: String) { p(c).edit().putString("anterior", v).apply() }
}
