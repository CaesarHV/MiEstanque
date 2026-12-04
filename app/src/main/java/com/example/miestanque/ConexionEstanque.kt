package com.example.miestanque

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.security.NetworkSecurityPolicy
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.Lifecycle
import androidx.activity.compose.LocalActivity
import androidx.lifecycle.repeatOnLifecycle
import com.example.miestanque.model.EstadoEstanque
import com.example.miestanque.repository.EstanqueWifiClient
import com.example.miestanque.repository.TokenEstanque
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.Locale

private const val PERMISO_RED = "android.permission.ACCESS_LOCAL_NETWORK"

internal fun Context.permisoRed() =
    Build.VERSION.SDK_INT < 37 || checkSelfPermission(PERMISO_RED) == PackageManager.PERMISSION_GRANTED

internal fun numeroLocal(valor: Double, decimales: Int): String =
    String.format(Locale.forLanguageTag("es-CL"), "%.${decimales}f", valor)

internal class ConexionEstanque {
    var estado by mutableStateOf<EstadoEstanque?>(null)
        private set
    var revision by mutableLongStateOf(0L)
        private set
    var consultando by mutableStateOf(true)
    var permiso by mutableStateOf(false)
    var ocupado by mutableStateOf(false)
    var mensaje by mutableStateOf<String?>(null)
    var ahora by mutableLongStateOf(SystemClock.elapsedRealtime())
    private var recibidoMs by mutableLongStateOf(ahora)

    val habilitada = NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("192.168.4.1")

    val edadMs: Long?
        get() = estado?.takeIf { it.tieneLectura }?.let {
            it.edadMs + (ahora - recibidoMs).coerceAtLeast(0)
        }

    val vigente: EstadoEstanque?
        get() = estado?.takeIf { it.vigente(edadMs ?: it.edadMs) }

    val descripcion: String
        get() = when {
            !habilitada -> "Conexión local disponible en la variante debug"
            !permiso -> "Se requiere permiso de red local"
            consultando && estado == null -> "Consultando ESP32…"
            estado == null -> "ESP32 sin comunicación"
            estado?.conectado == false -> "ESP32 accesible · Arduino desconectado"
            vigente == null -> "Lectura desactualizada"
            vigente?.sensorValido == false -> "ESP32 y Arduino conectados · Sensor inválido"
            else -> "ESP32 y Arduino conectados"
        }

    fun actualizar(nuevo: EstadoEstanque?) {
        recibidoMs = SystemClock.elapsedRealtime()
        ahora = recibidoMs
        estado = nuevo
        consultando = false
        revision++
    }
}

@Composable
internal fun recordarConexionEstanque(): ConexionEstanque {
    val contexto = LocalContext.current.applicationContext
    val lifecycle = (LocalActivity.current as ActivityPrivada).lifecycle
    val conexion = remember { ConexionEstanque() }
    LaunchedEffect(contexto, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            conexion.permiso = contexto.permisoRed()
            try {
                launch {
                    while (true) {
                        conexion.ahora = SystemClock.elapsedRealtime()
                        delay(200)
                    }
                }
                var espera = 1000L
                while (true) {
                    if (conexion.habilitada && conexion.permiso && !conexion.ocupado) {
                        conexion.actualizar(try {
                            EstanqueWifiClient.obtenerEstado(contexto)
                        } catch (_: IOException) {
                            null
                        })
                        espera = if (conexion.estado == null) (espera * 2).coerceAtMost(8000L) else 1000L
                    }
                    delay(espera)
                }
            } finally {
                conexion.actualizar(null)
                conexion.consultando = true
            }
        }
    }
    return conexion
}

@Composable
internal fun BotonPermisoRed(alConceder: (Boolean) -> Unit) {
    val contexto = LocalContext.current
    val solicitar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), alConceder)
    OutlinedButton(onClick = {
        if (contexto.permisoRed()) alConceder(true) else solicitar.launch(PERMISO_RED)
    }) {
        Text("Permitir acceso al ESP32")
    }
}

internal data class SolicitudEstanque(val cmd: String, val valor: Double? = null)

@Composable
internal fun ControlEstanque(
    uid: String,
    conexion: ConexionEstanque,
    contenido: @Composable ((SolicitudEstanque) -> Unit) -> Unit
) {
    val contexto = LocalContext.current.applicationContext
    val lifecycle = (LocalActivity.current as ActivityPrivada).lifecycle
    val scope = rememberCoroutineScope()
    var pendiente by remember { mutableStateOf<SolicitudEstanque?>(null) }
    var trabajo by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                kotlinx.coroutines.awaitCancellation()
            } finally {
                trabajo?.cancel()
                pendiente = null
            }
        }
    }

    fun enviar(solicitud: SolicitudEstanque, token: String) {
        if (conexion.ocupado || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        pendiente = null
        conexion.ocupado = true
        conexion.mensaje = null
        trabajo = scope.launch {
            try {
                val resultado = EstanqueWifiClient.enviarComando(
                    contexto, token, solicitud.cmd, solicitud.valor, conexion::actualizar
                )
                if (resultado.codigo == "TOKEN") TokenEstanque.limpiar()
                conexion.mensaje = resultado.mensaje
            } finally {
                conexion.ocupado = false
            }
        }
    }

    contenido { solicitud ->
        if (!conexion.ocupado && pendiente == null) {
            val token = TokenEstanque.obtener(uid)
            if (token == null) pendiente = solicitud else enviar(solicitud, token)
        }
    }

    pendiente?.let { solicitud ->
        var token by remember(solicitud) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendiente = null },
            title = { Text("Token del dispositivo") },
            text = {
                Column {
                    Text("Introduce el token de control del ESP32.")
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("Token") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = token.isNotBlank(),
                    onClick = {
                        val ingresado = token.trim()
                        TokenEstanque.guardar(uid, ingresado)
                        enviar(solicitud, ingresado)
                    }
                ) { Text("Enviar comando") }
            },
            dismissButton = { TextButton(onClick = { pendiente = null }) { Text("Cancelar") } }
        )
    }
}
