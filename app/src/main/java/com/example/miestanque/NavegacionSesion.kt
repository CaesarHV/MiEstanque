package com.example.miestanque

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.example.miestanque.repository.AuthRepository

internal fun Activity.abrirDestinoSesion(uid: String?) {
    val destino = when {
        uid == null -> LoginActivity::class.java
        preferenciasVinculacion().getBoolean("vinculado_$uid", false) ->
            DashboardActivity::class.java
        else -> VinculacionActivity::class.java
    }

    startActivity(
        Intent(this, destino)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    )
    finish()
}

internal fun Activity.guardarVinculacion(uid: String) {
    preferenciasVinculacion().edit().putBoolean("vinculado_$uid", true).apply()
}

private fun Activity.preferenciasVinculacion() =
    getSharedPreferences("miestanque_demo", Activity.MODE_PRIVATE)

abstract class ActivityPrivada : ComponentActivity() {
    protected val authRepository by lazy { AuthRepository() }
    protected lateinit var uidSesion: String
        private set

    final override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uid = authRepository.currentUser?.uid
        if (uid == null) {
            abrirDestinoSesion(null)
            return
        }

        uidSesion = uid
        mostrarPantalla()
    }

    override fun onResume() {
        super.onResume()
        if (!isFinishing) sesionVigente()
    }

    protected fun sesionVigente(): Boolean {
        val uidActual = authRepository.currentUser?.uid
        if (uidActual == uidSesion) return true

        abrirDestinoSesion(uidActual)
        return false
    }

    protected abstract fun mostrarPantalla()
}
