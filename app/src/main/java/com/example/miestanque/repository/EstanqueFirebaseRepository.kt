package com.example.miestanque.repository

import android.content.Context
import com.example.miestanque.model.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

internal data class FilaEstanque(val id: String, val datos: JsonObject, val pendiente: Boolean = false)

internal class EstanqueFirebaseRepository(contexto: Context, private val base: FirebaseDatabase) {
    companion object {
        const val URL_BASE = "https://miestanque-default-rtdb.firebaseio.com"
        private val gson = Gson()
        private val timestamp = mapOf(".sv" to "timestamp")
    }

    private val auth = FirebaseAuth.getInstance()
    private val http = FirebaseHttp(auth, URL_BASE)
    private val cola = ColaMediciones(contexto)
    private val vaciado = Mutex()
    private val cambios = MutableStateFlow(0L)
    val cambiosCola = cambios
    private var observacionFisica: ObservacionFisica? = null

    private data class ObservacionFisica(
        val uid: String, var alcanzable: Boolean? = null,
        var medicion: Medicion? = null, var muestra: Medicion? = null,
        var publicada: Medicion? = null, var ultimoIntento: Long = 0
    )

    fun limpiarSesion() {
        observacionFisica = null
    }

    fun cuentaActiva() = auth.currentUser?.uid

    private fun activo(uid: String) {
        if (cuentaActiva() != uid) throw IOException("La sesión cambió")
    }

    private fun ruta(uid: String, origen: OrigenEstanque) = "usuarios/$uid/estanques/${origen.ruta}"

    private fun escuchar(consulta: Query, uid: String) = callbackFlow {
        val escucha = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (cuentaActiva() == uid) trySend(snapshot)
            }

            override fun onCancelled(error: DatabaseError) {
                close(IOException("Firebase rechazó la lectura (${error.code})"))
            }
        }
        activo(uid)
        consulta.addValueEventListener(escucha)
        awaitClose { consulta.removeEventListener(escucha) }
    }

    fun conexion(uid: String) = escuchar(base.getReference(".info/connected"), uid)

    fun desfaseServidor(uid: String) = escuchar(base.getReference(".info/serverTimeOffset"), uid)

    fun estado(uid: String, origen: OrigenEstanque) =
        escuchar(base.getReference("${ruta(uid, origen)}/estado"), uid)

    fun lista(uid: String, origen: OrigenEstanque, destino: String) =
        escuchar(base.getReference("${ruta(uid, origen)}/$destino").orderByChild("capturadaMs").limitToLast(50), uid)

    fun filas(snapshot: DataSnapshot, origen: OrigenEstanque, destino: String): List<FilaEstanque> = snapshot.children.mapNotNull {
        val datos = gson.toJsonTree(it.value).takeIf { json -> json.isJsonObject }?.asJsonObject
        val id = it.key ?: return@mapNotNull null
        if (datos == null) return@mapNotNull null
        val valido = if (destino == "historial") medicion(datos, origen) != null else {
            datos.texto("origen") == origen.name &&
                EventoEstanque.entries.any { evento -> evento.name == datos.texto("evento") } &&
                (datos.numero("capturadaMs") ?: 0.0) > 0 && (datos.numero("sincronizadaMs") ?: 0.0) > 0
        }
        if (valido) FilaEstanque(id, datos) else null
    }.asReversed()

    fun leerMedicion(snapshot: DataSnapshot, origen: OrigenEstanque): Medicion? =
        medicion(gson.toJsonTree(snapshot.value), origen)

    private fun JsonObject.numero(clave: String): Double? =
        get(clave)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.asDouble?.takeIf { it.isFinite() }

    private fun JsonObject.texto(clave: String): String? =
        get(clave)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun medicion(json: com.google.gson.JsonElement, origen: OrigenEstanque): Medicion? {
        if (!json.isJsonObject) return null
        val datos = json.asJsonObject
        if (datos.texto("origen") != origen.name) return null
        val sincronizada = datos.numero("sincronizadaMs")?.toLong()?.takeIf { it > 0 } ?: return null
        return Medicion(
            datos.numero("distanciaCm") ?: return null,
            datos.numero("porcentaje") ?: return null,
            datos.numero("litros") ?: return null,
            datos.numero("capacidadL") ?: return null,
            datos.texto("nivel") ?: return null,
            datos.texto("rele") ?: return null,
            datos.texto("modo") ?: return null,
            datos.numero("capturadaMs")?.toLong() ?: return null,
            origen,
            sincronizada
        ).takeIf { it.valida() }
    }

    private fun payload(medicion: Medicion): JsonObject = gson.toJsonTree(mapOf(
        "distanciaCm" to medicion.distanciaCm,
        "porcentaje" to medicion.porcentaje,
        "litros" to medicion.litros,
        "capacidadL" to medicion.capacidadL,
        "nivel" to medicion.nivel,
        "rele" to medicion.rele,
        "modo" to medicion.modo,
        "capturadaMs" to medicion.capturadaMs,
        "origen" to medicion.origen.name,
        "sincronizadaMs" to timestamp
    )).asJsonObject

    private fun alerta(evento: EventoEstanque, origen: OrigenEstanque, ahora: Long) =
        RegistroPendiente("alertas", ahora, gson.toJson(mapOf(
            "evento" to evento.name, "origen" to origen.name, "capturadaMs" to ahora, "sincronizadaMs" to timestamp
        )))

    private fun historico(medicion: Medicion) =
        RegistroPendiente("historial", medicion.capturadaMs, payload(medicion).toString())

    suspend fun pendientes(uid: String, origen: OrigenEstanque): List<FilaEstanque> = withContext(Dispatchers.IO) {
        activo(uid)
        cola.consultar(uid, origen, recientes = true).map {
            FilaEstanque(it.id, JsonParser.parseString(it.json).asJsonObject.apply {
                addProperty("destino", it.destino)
                remove("sincronizadaMs")
            }, pendiente = true)
        }
    }

    private suspend fun encolar(uid: String, origen: OrigenEstanque, registros: List<RegistroPendiente>) {
        if (registros.isEmpty()) return
        withContext(Dispatchers.IO) {
            activo(uid)
            cola.guardar(uid, origen, registros)
        }
        cambios.value++
    }

    suspend fun sincronizar(uid: String, origen: OrigenEstanque, conectado: () -> Boolean): Int =
        vaciado.withLock {
            var confirmados = 0
            while (conectado()) {
                activo(uid)
                val lote = withContext(Dispatchers.IO) { cola.consultar(uid, origen, recientes = false) }
                if (lote.isEmpty()) break
                for (registro in lote) {
                    if (!conectado()) return@withLock confirmados
                    val respuesta = http.guardar(
                        "${ruta(uid, origen)}/${registro.destino}/${registro.id}", uid, "null_etag", registro.json
                    )
                    if (respuesta.codigo != 200) {
                        // La autorización de registros inmutables también puede rechazar un reenvío ya aceptado.
                        val existente = if (respuesta.codigo == 412 && respuesta.cuerpo.isNotEmpty()) respuesta else
                            http.consultar("${ruta(uid, origen)}/${registro.destino}/${registro.id}", uid)
                        if (existente.codigo !in setOf(200, 412) || !esRegistroConfirmado(existente.cuerpo, registro.json)) {
                            throw IOException("Firebase no confirmó el registro (${respuesta.codigo})")
                        }
                    }
                    withContext(Dispatchers.IO) { cola.quitar(uid, registro.id) }
                    confirmados++
                    cambios.value++
                }
            }
            confirmados
        }

    private fun esRegistroConfirmado(remoto: String, local: String): Boolean {
        val confirmado = JsonParser.parseString(remoto)
        if (!confirmado.isJsonObject || confirmado.asJsonObject.get("sincronizadaMs")
                ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber } == null) return false
        val a = confirmado.asJsonObject.apply { remove("sincronizadaMs") }
        val b = JsonParser.parseString(local).asJsonObject.apply { remove("sincronizadaMs") }
        return a == b
    }

    suspend fun muestraOffline(uid: String, base: Medicion, porcentaje: Double) {
        val muestra = simular(base, AccionVirtual.NIVEL, porcentaje, System.currentTimeMillis())
        encolar(uid, OrigenEstanque.SIMULACION, listOf(historico(muestra)))
    }

    suspend fun cambiarSimulacion(
        uid: String, accion: AccionVirtual, valor: Double?, reloj: () -> Long,
        conectado: () -> Boolean
    ): Boolean = actualizarSimulacion(uid, accion, valor, reloj, conectado, { 0 })

    suspend fun avanzarSimulacion(
        uid: String, reloj: () -> Long, conectado: () -> Boolean, conexionContinuaMs: () -> Long
    ): Boolean = actualizarSimulacion(uid, null, null, reloj, conectado, conexionContinuaMs)

    private suspend fun actualizarSimulacion(
        uid: String, accion: AccionVirtual?, valor: Double?, reloj: () -> Long,
        conectado: () -> Boolean, conexionContinuaMs: () -> Long
    ): Boolean {
        val origen = OrigenEstanque.SIMULACION
        val rutaEstado = "${ruta(uid, origen)}/estado"
        repeat(4) {
            if (!conectado()) throw IOException("Conecta Firebase para cambiar el estado compartido")
            val actual = http.consultar(rutaEstado, uid)
            val etag = actual.etag?.takeIf { actual.codigo == 200 } ?: throw IOException("Firebase no confirmó la lectura")
            val json = JsonParser.parseString(actual.cuerpo)
            val anterior = medicion(json, origen)
            if (!json.isJsonNull && anterior == null) throw IOException("Estado simulado inválido")
            if (accion != null && anterior == null) throw IOException("Primero inicializa la simulación")
            val ahora = reloj()
            val tiempos = if (anterior != null) json.asJsonObject.getAsJsonObject("simulacion") else null
            val previo = anterior?.let {
                if (tiempos == null) EstadoVirtual(it).normalizar(ahora)
                else EstadoVirtual(it,
                    tiempos.numero("venceMs")?.toLong() ?: 0,
                    tiempos.numero("bloqueoHastaMs")?.toLong() ?: 0,
                    tiempos.numero("ultimaMuestraMs")?.toLong() ?: 0)
            }
            val nuevo = previo?.cambiar(accion, valor, ahora, if (tiempos != null) conexionContinuaMs() else 0)
                ?: EstadoVirtual(simulacionInicial(ahora)).normalizar(ahora)
            if (nuevo === previo && tiempos != null) return false
            val muestra = previo != null && nuevo.guardarMuestra(previo, accion, ahora)
            val medicion = nuevo.medicion.copy(capturadaMs = ahora)
            val datos = payload(medicion).apply {
                add("simulacion", gson.toJsonTree(mapOf(
                    "venceMs" to nuevo.venceMs,
                    "bloqueoHastaMs" to nuevo.bloqueoHastaMs,
                    "ultimaMuestraMs" to if (muestra) ahora else nuevo.ultimaMuestraMs
                )))
            }
            if (!conectado()) throw IOException("Firebase se desconectó antes del cambio")
            when (http.guardar(rutaEstado, uid, etag, datos.toString(), conectado).codigo) {
                412 -> return@repeat
                200 -> {
                    if (previo != null) {
                        val alertas = eventos(anterior, medicion).map { alerta(it, origen, ahora) }
                        val registros = listOfNotNull(medicion.takeIf { muestra }?.let(::historico)) + alertas
                        withContext(NonCancellable) { encolar(uid, origen, registros) }
                    }
                    return true
                }
                else -> throw IOException("Firebase no confirmó el cambio de simulación")
            }
        }
        if (accion == null) return false
        throw IOException("Hubo cambios simultáneos. Vuelve a intentarlo")
    }

    suspend fun observarFisico(uid: String, estado: EstadoEstanque?, conectado: () -> Boolean) {
        activo(uid)
        val observacion = observacionFisica?.takeIf { it.uid == uid }
            ?: ObservacionFisica(uid).also { observacionFisica = it }
        val ahora = System.currentTimeMillis()
        val medicion = estado?.let { Medicion.fisica(it, ahora) }
        val alcanzable = estado != null
        val eventos = eventos(observacion.medicion, medicion, observacion.alcanzable, alcanzable)
        val alerta = eventos.map { alerta(it, OrigenEstanque.FISICO, ahora) }
        val muestra = medicion?.takeIf { muestraRelevante(observacion.muestra, it) }
        encolar(uid, OrigenEstanque.FISICO, alerta + listOfNotNull(muestra?.let(::historico)))
        observacion.alcanzable = alcanzable
        if (medicion != null) observacion.medicion = medicion
        if (muestra != null) observacion.muestra = muestra
        if (medicion == null || !conectado() || !muestraRelevante(observacion.publicada, medicion) ||
            ahora - observacion.ultimoIntento < 5000) return
        observacion.ultimoIntento = ahora
        val rutaEstado = "${ruta(uid, OrigenEstanque.FISICO)}/estado"
        val actual = http.consultar(rutaEstado, uid)
        val etag = actual.etag?.takeIf { actual.codigo == 200 } ?: throw IOException("Firebase no confirmó la lectura física")
        val anterior = medicion(JsonParser.parseString(actual.cuerpo), OrigenEstanque.FISICO)
        if (conectado() && muestraRelevante(anterior, medicion) && System.currentTimeMillis() - medicion.capturadaMs < 3000) {
            val resultado = http.guardar(rutaEstado, uid, etag, payload(medicion).toString())
            if (resultado.codigo != 200 && resultado.codigo != 412) throw IOException("Firebase no confirmó el estado físico")
            if (resultado.codigo == 200) observacion.publicada = medicion
        } else if (anterior != null) {
            observacion.publicada = anterior
        }
    }
}
