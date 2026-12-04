package com.example.miestanque

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.miestanque.model.OrigenEstanque
import com.google.firebase.auth.FirebaseAuth
import androidx.activity.ComponentActivity
import com.example.miestanque.repository.AuthRepository
import com.example.miestanque.repository.TokenEstanque

internal fun Activity.abrirDestinoSesion(uid: String?) {
    val destino = when {
        uid == null -> LoginActivity::class.java
        origenGuardado(uid) == OrigenEstanque.SIMULACION || vinculacionCompleta(uid) ->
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
    preferenciasVinculacion().edit().putBoolean("wifi_verificada_$uid", true).apply()
}

internal fun Activity.vinculacionCompleta(uid: String) =
    preferenciasVinculacion().getBoolean("wifi_verificada_$uid", false)

internal fun Activity.origenGuardado(uid: String) =
    if (preferenciasVinculacion().getBoolean("simulacion_$uid", false)) OrigenEstanque.SIMULACION
    else OrigenEstanque.FISICO

private fun Activity.preferenciasVinculacion() =
    getSharedPreferences("miestanque_demo", Activity.MODE_PRIVATE)

abstract class ActivityPrivada : ComponentActivity() {
    protected val authRepository by lazy { AuthRepository() }
    internal lateinit var uidSesion: String
        private set

    internal var origen by mutableStateOf(OrigenEstanque.FISICO)
        private set

    private val escuchaSesion = FirebaseAuth.AuthStateListener {
        if (!isFinishing && ::uidSesion.isInitialized) sesionVigente()
    }

    internal fun elegirOrigen(nuevo: OrigenEstanque) {
        if (!sesionVigente()) return
        preferenciasVinculacion().edit().putBoolean("simulacion_$uidSesion", nuevo == OrigenEstanque.SIMULACION).apply()
        origen = nuevo
    }

    override fun onStart() {
        super.onStart()
        if (::uidSesion.isInitialized) FirebaseAuth.getInstance().addAuthStateListener(escuchaSesion)
    }

    override fun onStop() {
        FirebaseAuth.getInstance().removeAuthStateListener(escuchaSesion)
        super.onStop()
    }

    final override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uid = authRepository.currentUser?.uid
        if (uid == null) {
            abrirDestinoSesion(null)
            return
        }

        uidSesion = uid
        origen = origenGuardado(uid)
        mostrarPantalla()
    }

    override fun onResume() {
        super.onResume()
        if (!isFinishing && ::uidSesion.isInitialized && sesionVigente()) origen = origenGuardado(uidSesion)
    }

    protected fun sesionVigente(): Boolean {
        val uidActual = authRepository.currentUser?.uid
        if (uidActual == uidSesion) return true

        TokenEstanque.limpiar()
        (application as MiEstanqueApplication).datosEstanque.limpiarSesion()
        abrirDestinoSesion(uidActual)
        return false
    }

    protected fun cerrarSesionPrivada() {
        (application as MiEstanqueApplication).datosEstanque.limpiarSesion()
        authRepository.cerrarSesion()
        abrirDestinoSesion(null)
    }

    protected abstract fun mostrarPantalla()
}
