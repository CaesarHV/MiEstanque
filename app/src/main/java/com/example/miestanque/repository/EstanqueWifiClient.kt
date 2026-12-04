package com.example.miestanque.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.miestanque.model.EstadoEstanque
import com.example.miestanque.model.ResultadoComando
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.Strictness
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Proxy
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal object EstanqueWifiClient {
    private const val HOST = "192.168.4.1"
    private const val TIMEOUT_MS = 2500
    private const val MAX_RESPUESTA = 2048
    private val redOcupada = Mutex()
    private val comandoOcupado = Mutex()

    suspend fun obtenerEstado(contexto: Context): EstadoEstanque =
        redOcupada.withLock { leerEstado(contexto) }

    suspend fun enviarComando(
        contexto: Context,
        token: String,
        cmd: String,
        valor: Double?,
        alActualizar: (EstadoEstanque?) -> Unit
    ): ResultadoComando {
        require(cmd in setOf("ON", "OFF", "AUTO", "CAP"))
        require(if (cmd == "CAP") valor != null && valor in 0.1..100000.0 else valor == null)
        if (!comandoOcupado.tryLock()) {
            return ResultadoComando(false, "OCUPADO", "Ya hay un comando en curso")
        }
        try {
            return redOcupada.withLock {
                val cuerpo = buildString {
                    append("token=").append(URLEncoder.encode(token, "UTF-8"))
                    append("&cmd=").append(cmd)
                    if (valor != null) append("&valor=").append(String.format(Locale.US, "%.2f", valor))
                }.toByteArray(Charsets.UTF_8)
                val resultado = try {
                    val (http, texto) = solicitar(contexto, "/api/comando", cuerpo)
                    interpretarComando(http, texto, cmd)
                } catch (_: IOException) {
                    ResultadoComando(false, "SIN_RESPUESTA", SIN_CONFIRMACION)
                }
                // El ACK de UART puede llegar antes de la siguiente trama de telemetría.
                delay(1050)
                alActualizar(try {
                    leerEstado(contexto)
                } catch (_: IOException) {
                    null
                })
                resultado
            }
        } finally {
            comandoOcupado.unlock()
        }
    }

    private suspend fun leerEstado(contexto: Context): EstadoEstanque {
        val (http, texto) = solicitar(contexto, "/api/estado")
        if (http != 200) throw IOException("Respuesta HTTP inesperada")
        return interpretarEstado(texto)
    }

    @Suppress("DEPRECATION")
    private suspend fun solicitar(contexto: Context, ruta: String, cuerpo: ByteArray? = null): Pair<Int, String> =
        withContext(Dispatchers.IO) {
            suspendCancellableCoroutine { operacion ->
                val redes = contexto.getSystemService(ConnectivityManager::class.java)
                val destino = InetAddress.getByName(HOST)
                var conexion: HttpURLConnection? = null
                try {
                    operacion.context.ensureActive()
                    val wifi = redes?.allNetworks?.firstOrNull { red ->
                        redes.getNetworkCapabilities(red)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                            redes.getLinkProperties(red)?.routes?.any { rutaWifi ->
                                rutaWifi.gateway == destino && rutaWifi.isDefaultRoute ||
                                    !rutaWifi.hasGateway() && !rutaWifi.isDefaultRoute && rutaWifi.matches(destino)
                            } == true
                    } ?: throw IOException("Wi-Fi local no disponible")
                    val con = wifi.openConnection(URL("http://$HOST$ruta"), Proxy.NO_PROXY) as HttpURLConnection
                    conexion = con
                    operacion.invokeOnCancellation { con.disconnect() }
                    operacion.context.ensureActive()
                    con.instanceFollowRedirects = false
                    con.connectTimeout = TIMEOUT_MS
                    con.readTimeout = TIMEOUT_MS
                    con.useCaches = false
                    con.setRequestProperty("Connection", "close")
                    if (cuerpo != null) {
                        con.requestMethod = "POST"
                        con.doOutput = true
                        // Streaming de longitud fija impide reenvíos de un cuerpo almacenado.
                        con.setFixedLengthStreamingMode(cuerpo.size)
                        con.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                        con.outputStream.use { it.write(cuerpo) }
                    }
                    val http = con.responseCode
                    if (http in 300..399) throw IOException("Redirección rechazada")
                    val flujo = if (http == 200) con.inputStream else con.errorStream
                    val respuesta = leer(flujo ?: throw IOException("Respuesta vacía")) {
                        operacion.context.ensureActive()
                    }
                    operacion.resume(http to respuesta)
                } catch (e: IOException) {
                    operacion.resumeWithException(e)
                } catch (_: SecurityException) {
                    operacion.resumeWithException(IOException("Acceso a red local no disponible"))
                } finally {
                    conexion?.disconnect()
                }
            }
        }

    private fun leer(flujo: InputStream, verificarActiva: () -> Unit): String = flujo.use {
        val bytes = ByteArray(MAX_RESPUESTA + 1)
        var total = 0
        while (total < bytes.size) {
            verificarActiva()
            val cantidad = it.read(bytes, total, bytes.size - total)
            if (cantidad < 0) return@use String(bytes, 0, total, Charsets.UTF_8)
            total += cantidad
        }
        throw IOException("Respuesta demasiado grande")
    }
}

private val json = GsonBuilder().setStrictness(Strictness.STRICT).create()
private const val SIN_CONFIRMACION = "No se pudo confirmar el resultado del comando"

private fun objeto(texto: String): JsonObject = try {
    json.fromJson(texto, JsonObject::class.java) ?: throw IOException("Respuesta vacía")
} catch (e: JsonParseException) {
    throw IOException("Respuesta JSON inválida", e)
}

private fun JsonObject.campo(clave: String) =
    getAsJsonPrimitiveSeguro(clave) ?: throw IOException("Campo inválido: $clave")

private fun JsonObject.getAsJsonPrimitiveSeguro(clave: String) =
    get(clave)?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive

private fun JsonObject.booleano(clave: String): Boolean =
    campo(clave).takeIf { it.isBoolean }?.asBoolean ?: throw IOException("Indicador inválido")

private fun JsonObject.texto(clave: String): String =
    campo(clave).takeIf { it.isString }?.asString ?: throw IOException("Texto inválido")

private fun JsonObject.numero(clave: String): Double =
    campo(clave).takeIf { it.isNumber }?.asDouble?.takeIf { it.isFinite() }
        ?: throw IOException("Número inválido: $clave")

private fun JsonObject.medicion(clave: String, rango: ClosedFloatingPointRange<Double>): Double? {
    val valor = numero(clave)
    if (valor == -1.0) return null
    if (valor !in rango) throw IOException("Medición fuera de rango: $clave")
    return valor
}

internal fun interpretarEstado(texto: String): EstadoEstanque {
    val datos = objeto(texto)
    val edad = datos.numero("edad_ms")
    if (edad !in 0.0..4294967295.0 || edad % 1 != 0.0) throw IOException("Antigüedad inválida")
    val estado = datos.texto("estado")
    val bomba = datos.texto("bomba")
    val modo = datos.texto("modo")
    if (estado !in setOf("INICIO", "BAJO", "MEDIO", "NORMAL", "ERROR") ||
        bomba !in setOf("ON", "OFF", "BLOQ") || modo !in setOf("AUTO", "MANUAL", "PAUSA")
    ) throw IOException("Estado desconocido")
    val litros = datos.medicion("litros", 0.0..100000.0)
    val capacidad = datos.medicion("capacidad_l", 0.1..100000.0)
    if (litros != null && capacidad != null && litros > capacidad) throw IOException("Volumen inválido")
    return EstadoEstanque(
        conectado = datos.booleano("conectado"),
        edadMs = edad.toLong(),
        distanciaCm = datos.medicion("distancia_cm", 0.0..400.0),
        porcentaje = datos.medicion("porcentaje", 0.0..100.0),
        litros = litros,
        capacidadL = capacidad,
        estado = estado,
        bomba = bomba,
        modo = modo
    )
}

private val rechazos = mapOf(
    "TOKEN" to (401 to "Token incorrecto"),
    "LIMITE" to (429 to "Espera un momento entre comandos"),
    "RANGO" to (400 to "Valor fuera de rango"),
    "COMANDO" to (400 to "Comando no permitido"),
    "FORMATO" to (409 to "El Arduino rechazó el formato"),
    "SENSOR" to (409 to "El Arduino informa un fallo en el sensor"),
    "BLOQUEADA" to (409 to "Relé bloqueado por seguridad"),
    "NIVEL_ALTO" to (409 to "El estanque alcanzó el umbral de apagado"),
    "SIN_RESPUESTA" to (504 to SIN_CONFIRMACION)
)
private val confirmaciones = mapOf(
    "ON" to "Llenado manual confirmado",
    "OFF" to "Pausa confirmada",
    "AUTO" to "Modo automático confirmado",
    "CAP" to "Capacidad confirmada por el Arduino"
)

internal fun interpretarComando(http: Int, texto: String, cmd: String): ResultadoComando {
    val datos = objeto(texto)
    val ok = datos.booleano("ok")
    val respuesta = datos.texto("respuesta").split(';')
    if (respuesta.size != 3 || respuesta[0] != "R") throw IOException("ACK inválido")
    val codigo = respuesta[2]
    if (ok && http == 200 && respuesta[1] == "OK" && codigo == cmd) {
        confirmaciones[codigo]?.let { return ResultadoComando(true, codigo, it) }
    }
    val rechazo = rechazos[codigo]
    if (!ok && respuesta[1] == "ERR" && rechazo != null && rechazo.first == http) {
        return ResultadoComando(false, codigo, rechazo.second)
    }
    throw IOException("ACK inconsistente")
}
