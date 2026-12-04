package com.example.miestanque

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.miestanque.model.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.math.roundToInt

internal class PantallaEstanque(val fisica: ConexionEstanque?, val nube: NubeEstanque) {
    val simulada get() = nube.origen == OrigenEstanque.SIMULACION
    val medicionVirtual get() = nube.estado.takeIf { simulada }
    val lecturaFisica get() = fisica?.vigente
    val capacidad get() = if (simulada) medicionVirtual?.capacidadL else lecturaFisica?.capacidadL
    val rele get() = if (simulada) medicionVirtual?.rele else lecturaFisica?.bomba
    val modo get() = if (simulada) medicionVirtual?.modo else lecturaFisica?.modo
    val ocupado get() = fisica?.ocupado ?: nube.ocupado
    val controlDisponible get() = nube.activa() && if (simulada) nube.simulacionEnLinea() && medicionVirtual != null
        else fisica?.estado != null && fisica.permiso
    val mensaje get() = fisica?.mensaje ?: nube.mensaje
}

@Composable
internal fun recordarPantalla(origen: OrigenEstanque, dashboard: Boolean): PantallaEstanque {
    val nube = recordarNube(origen, avanzar = dashboard)
    val fisica = if (origen == OrigenEstanque.FISICO) recordarConexionEstanque() else null
    if (dashboard && fisica != null) {
        val actividad = LocalActivity.current as ActivityPrivada
        LaunchedEffect(nube, fisica) {
            actividad.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                snapshotFlow { Triple(fisica.revision, fisica.consultando, nube.conectada) }.collect { (_, consultando, _) ->
                    if (!consultando && fisica.permiso && fisica.habilitada && nube.activa()) {
                        try {
                            nube.repo.observarFisico(nube.uid, fisica.estado, nube::enLinea)
                        } catch (e: IOException) {
                            nube.falloSync = e.message
                        }
                    }
                }
            }
        }
    }
    return remember(fisica, nube) { PantallaEstanque(fisica, nube) }
}

@Composable
internal fun ControlesModo(
    pantalla: PantallaEstanque,
    contenido: @Composable ((SolicitudEstanque) -> Unit, (Double) -> Unit) -> Unit
) {
    val nube = pantalla.nube
    val actividad = LocalActivity.current as ActivityPrivada
    val scope = rememberCoroutineScope()
    var trabajo by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(nube) {
        actividad.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                awaitCancellation()
            } finally {
                trabajo?.cancel()
            }
        }
    }

    fun virtual(tarea: suspend () -> String) {
        if (nube.ocupado || !nube.activa() || !actividad.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        nube.mensaje = null
        nube.ocupado = true
        trabajo = scope.launch {
            try {
                nube.mensaje = tarea()
            } catch (e: IOException) {
                nube.mensaje = e.message
            } catch (e: IllegalArgumentException) {
                nube.mensaje = e.message
            } catch (_: android.database.sqlite.SQLiteException) {
                nube.mensaje = "No fue posible guardar el registro local"
            } finally {
                nube.ocupado = false
            }
        }
    }

    fun despachar(fisico: (SolicitudEstanque) -> Unit, solicitud: SolicitudEstanque) {
        paraOrigen(nube.origen, { fisico(solicitud) }, {
            virtual {
                nube.repo.cambiarSimulacion(
                    nube.uid, AccionVirtual.valueOf(solicitud.cmd), solicitud.valor,
                    nube::tiempoFirebase, nube::simulacionEnLinea
                )
                "Cambio virtual confirmado por Firebase"
            }
        })
    }

    if (pantalla.fisica != null) {
        ControlEstanque(nube.uid, pantalla.fisica) { fisico ->
            contenido({ despachar(fisico, it) }, {})
        }
    } else {
        contenido({ despachar({}, it) }, { porcentaje ->
            val base = pantalla.medicionVirtual
            if (base != null) virtual {
                nube.repo.muestraOffline(nube.uid, base, porcentaje)
                "Muestra guardada en el historial local"
            }
        })
    }
}

@Composable
internal fun ControlNivelVirtual(
    pantalla: PantallaEstanque, enviar: (SolicitudEstanque) -> Unit, guardarMuestra: (Double) -> Unit
) {
    val estado = pantalla.medicionVirtual ?: run {
        Text("La simulación necesita una primera conexión a Firebase.")
        return
    }
    var nivelPropuesto by remember { mutableStateOf<Float?>(null) }
    val nivel = nivelPropuesto ?: estado.porcentaje.toFloat()
    var confirmar by remember { mutableStateOf<Double?>(null) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text("Nivel propuesto · ${nivel.roundToInt()} %")
            Slider(nivel, { nivelPropuesto = it }, valueRange = 0f..100f, enabled = !pantalla.ocupado)
            if (pantalla.nube.conectada) {
                Button(enabled = pantalla.controlDisponible && !pantalla.ocupado, onClick = {
                    confirmar = nivel.roundToInt().toDouble()
                }) { Text("Aplicar nivel compartido") }
            } else {
                Text("La muestra se añadirá al historial cuando vuelva Internet.")
                Button(enabled = !pantalla.ocupado, onClick = {
                    guardarMuestra(nivel.roundToInt().toDouble())
                    nivelPropuesto = null
                }) { Text("Guardar muestra local en historial") }
            }
        }
    }
    confirmar?.let { porcentaje ->
        AlertDialog(
            onDismissRequest = { confirmar = null },
            title = { Text("Confirmar nivel virtual") },
            text = { Text("¿Aplicar ${porcentaje.toInt()} % al estado compartido?") },
            confirmButton = {
                TextButton(enabled = pantalla.controlDisponible && !pantalla.ocupado, onClick = {
                    confirmar = null
                    nivelPropuesto = null
                    enviar(SolicitudEstanque("NIVEL", porcentaje))
                }) { Text("Confirmar") }
            },
            dismissButton = { TextButton(onClick = { confirmar = null }) { Text("Cancelar") } }
        )
    }
}
