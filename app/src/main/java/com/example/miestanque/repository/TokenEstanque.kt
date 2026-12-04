package com.example.miestanque.repository

internal object TokenEstanque {
    private var sesion: Pair<String, String>? = null

    fun obtener(uid: String): String? = sesion?.takeIf { it.first == uid }?.second

    fun guardar(uid: String, token: String) {
        sesion = uid to token
    }

    fun limpiar() {
        sesion = null
    }
}
