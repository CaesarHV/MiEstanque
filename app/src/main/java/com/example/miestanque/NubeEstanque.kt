package com.example.miestanque

import android.os.SystemClock
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.miestanque.model.*
import com.example.miestanque.repository.EstanqueFirebaseRepository
import com.example.miestanque.repository.FilaEstanque
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal class NubeEstanque(val uid: String, val origen: OrigenEstanque, val repo: EstanqueFirebaseRepository) {
    var conectada by mutableStateOf(false)
        private set
    private var revisionConexion by mutableLongStateOf(0)

    fun actualizarConexion(online: Boolean) {
        if (conectada != online) revisionConexion++
        conectada = online
    }
    var estado by mutableStateOf<Medicion?>(null)
    var estadoRecibido by mutableStateOf(false)
    var reloj by mutableStateOf<Pair<Long, Long>?>(null)
    var falloSimulacion by mutableStateOf<String?>(null)

    fun tiempoFirebase(): Long {
        val (servidorMs, monotonoMs) = reloj ?: throw IOException("Esperando el reloj de Firebase")
        return servidorMs + SystemClock.elapsedRealtime() - monotonoMs
    }

    fun simulacionEnLinea() = enLinea() && reloj != null

    suspend fun simularEnPrimerPlano() {
        snapshotFlow { revisionConexion.takeIf { simulacionEnLinea() } }.collectLatest { revision ->
            if (revision == null) return@collectLatest
            val vigente = { simulacionEnLinea() && revisionConexion == revision }
            var desdeLectura: Long? = null
            while (vigente()) {
                val local = estado
                if (estadoRecibido && requiereAvanceVirtual(local)) {
                    if (!ocupado) {
                        try {
                            repo.avanzarSimulacion(uid, ::tiempoFirebase, vigente) {
                                desdeLectura?.let { SystemClock.elapsedRealtime() - it } ?: 0
                            }
                            if (desdeLectura == null) desdeLectura = SystemClock.elapsedRealtime()
                            falloSimulacion = null
                        } catch (e: IOException) {
                            if (vigente()) {
                                desdeLectura = null
                                falloSimulacion = e.message
                                delay(2_000)
                            }
                        } catch (_: android.database.sqlite.SQLiteException) {
                            falloSync = "No fue posible guardar el registro local"
                            delay(2_000)
                        }
                    }
                }
                delay(400)
            }
        }
    }
    var remotos by mutableStateOf(emptyList<FilaEstanque>())
    var pendientes by mutableStateOf(emptyList<FilaEstanque>())
    var falloLectura by mutableStateOf<String?>(null)
    var falloSync by mutableStateOf<String?>(null)
    var mensaje by mutableStateOf<String?>(null)
    var ocupado by mutableStateOf(false)
    var confirmada by mutableStateOf(false)

    fun activa() = repo.cuentaActiva() == uid
    fun enLinea() = conectada && activa()
}

@Composable
internal fun recordarNube(
    origen: OrigenEstanque, destino: String? = null, leerEstado: Boolean = true, avanzar: Boolean = false
): NubeEstanque {
    val actividad = LocalActivity.current as ActivityPrivada
    val uid = actividad.uidSesion
    val repo = (actividad.application as MiEstanqueApplication).datosEstanque
    val nube = remember(uid, origen, destino) { NubeEstanque(uid, origen, repo) }

    LaunchedEffect(nube) {
        actividad.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                launch {
                    repo.conexion(uid).catch { nube.falloLectura = it.message }.collect {
                        nube.actualizarConexion(it.getValue(Boolean::class.java) == true)
                    }
                }
                if (origen == OrigenEstanque.SIMULACION) {
                    launch {
                        repo.desfaseServidor(uid).catch { nube.falloLectura = it.message }.collect {
                            val desfase = it.getValue(Long::class.java)
                            nube.reloj = desfase?.let { ms ->
                                (System.currentTimeMillis() + ms) to SystemClock.elapsedRealtime()
                            }
                        }
                    }
                    if (avanzar) launch {
                        actividad.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                            nube.simularEnPrimerPlano()
                        }
                    }
                }
                if (leerEstado || origen == OrigenEstanque.SIMULACION) launch {
                    repo.estado(uid, origen).catch { nube.falloLectura = it.message }.collect {
                        nube.estado = repo.leerMedicion(it, origen)
                        nube.estadoRecibido = true
                    }
                }
                if (destino != null) launch {
                    repo.lista(uid, origen, destino).catch { nube.falloLectura = it.message }.collect {
                        nube.remotos = repo.filas(it, origen, destino)
                    }
                }
                launch {
                    repo.cambiosCola.collect {
                        try {
                            nube.pendientes = repo.pendientes(uid, origen)
                        } catch (e: IOException) {
                            nube.falloSync = e.message
                        } catch (_: android.database.sqlite.SQLiteException) {
                            nube.falloSync = "No fue posible leer los registros locales"
                        }
                    }
                }
                launch {
                    repo.cambiosCola.combine(snapshotFlow { nube.conectada }) { _, online -> online }
                        .collect { online ->
                            if (!online) return@collect
                            while (nube.enLinea()) {
                                try {
                                    for (fuente in listOf(origen) + OrigenEstanque.entries.filter { it != origen }) {
                                        if (repo.sincronizar(uid, fuente, nube::enLinea) > 0) nube.confirmada = true
                                    }
                                    nube.falloSync = null
                                    break
                                } catch (e: IOException) {
                                    nube.falloSync = e.message
                                    delay(15_000)
                                } catch (_: android.database.sqlite.SQLiteException) {
                                    nube.falloSync = "No fue posible acceder a los registros locales"
                                    delay(15_000)
                                }
                            }
                        }
                }
                awaitCancellation()
            } finally {
                nube.actualizarConexion(false)
                nube.estado = null
                nube.estadoRecibido = false
                nube.reloj = null
                nube.falloSimulacion = null
                nube.remotos = emptyList()
                nube.pendientes = emptyList()
            }
        }
    }

    return nube
}

@Composable
internal fun EstadoFirebase(nube: NubeEstanque) {
    if (!nube.activa()) return
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(if (nube.conectada) "Firebase conectado" else "Firebase sin conexión")
        if (!nube.conectada && (nube.estado != null || nube.remotos.isNotEmpty() || nube.pendientes.isNotEmpty())) {
            Text("Datos disponibles en este dispositivo")
        }
        if (nube.pendientes.isNotEmpty()) Text("Sincronización pendiente · registros locales")
        if (nube.confirmada) Text("Sincronización confirmada por Firebase")
        nube.falloLectura?.let { Text("Error de lectura · $it", color = MaterialTheme.colorScheme.error) }
        nube.falloSimulacion?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        nube.falloSync?.let { Text("Error de sincronización · $it", color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
internal fun SelectorOrigen(actual: OrigenEstanque, cambiar: (OrigenEstanque) -> Unit) {
    Column {
        if (actual == OrigenEstanque.SIMULACION) IndicadorSimulacion()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(actual == OrigenEstanque.FISICO, { cambiar(OrigenEstanque.FISICO) }, { Text("Físico") })
            FilterChip(actual == OrigenEstanque.SIMULACION, { cambiar(OrigenEstanque.SIMULACION) }, { Text("Simulación") })
        }
    }
}

@Composable
internal fun IndicadorSimulacion() {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer) {
        Text("MODO SIMULACIÓN", Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

internal fun fechaRegistro(ms: Long): String =
    SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.forLanguageTag("es-CL")).format(Date(ms))

internal fun NubeEstanque.filas(destino: String): List<FilaEstanque> {
    val locales = pendientes.filter { it.datos.get("destino")?.asString == destino }
    return (remotos + locales).distinctBy { it.id }
        .sortedByDescending { it.datos.get("capturadaMs")?.asLong ?: 0 }.take(50)
}

@Composable
internal fun ListaRegistros(nube: NubeEstanque, destino: String) {
    if (!nube.activa()) return
    val filas = nube.filas(destino)
    if (filas.isEmpty()) Text("Aún no hay registros")
    for (fila in filas) {
        val datos = fila.datos
        val captura = datos.get("capturadaMs")?.asLong ?: continue
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text(fechaRegistro(captura))
                if (destino == "historial") {
                    val porcentaje = datos.get("porcentaje")?.asDouble ?: 0.0
                    val litros = datos.get("litros")?.asDouble ?: 0.0
                    Text("${numeroLocal(porcentaje, 1)} % · ${numeroLocal(litros, 2)} L")
                } else {
                    EventoEstanque.entries.firstOrNull { it.name == datos.get("evento")?.asString }?.let { Text(it.titulo) }
                }
                Text(if (nube.origen == OrigenEstanque.SIMULACION) "Simulación" else "Físico")
                val sincronizada = datos.get("sincronizadaMs")?.asLong
                if (fila.pendiente) Text("Pendiente de sincronización")
                else if (sincronizada != null) Text("Sincronizada · ${fechaRegistro(sincronizada)}")
            }
        }
    }
}
