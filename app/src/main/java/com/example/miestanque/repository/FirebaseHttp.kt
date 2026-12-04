package com.example.miestanque.repository

import android.os.SystemClock
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class FalloFirebaseHttp(
    val categoria: String,
    mensaje: String,
    causa: Throwable? = null,
    val escrituraIncierta: Boolean = false
) : IOException(mensaje, causa)

internal fun categoriaHttp(codigo: Int): String = when (codigo) {
    200 -> "confirmado"
    400 -> "solicitud_invalida"
    401, 403 -> "autenticacion_o_reglas"
    412 -> "conflicto_etag"
    429 -> "limite_solicitudes"
    in 500..599 -> "error_servidor"
    else -> "http_inesperado"
}

internal const val TAG_FIREBASE = "MiEstanqueFirebase"

internal class FirebaseHttp(private val auth: FirebaseAuth, private val urlBase: String) {
    data class Respuesta(val codigo: Int, val etag: String?, val cuerpo: String)

    suspend fun consultar(
        ruta: String, uid: String, operacion: String = "lectura", intento: Int = 1
    ): Respuesta = solicitar(ruta, uid, null, null, { true }, operacion, intento)
    suspend fun guardar(
        ruta: String, uid: String, etag: String, json: String, disponible: () -> Boolean = { true },
        operacion: String = "escritura", intento: Int = 1
    ): Respuesta = solicitar(ruta, uid, etag, json, disponible, operacion, intento)

    private suspend fun token(uid: String): String = suspendCancellableCoroutine { operacion ->
        val cuenta = auth.currentUser?.takeIf { it.uid == uid }
        if (cuenta == null) {
            operacion.resumeWithException(FalloFirebaseHttp("sesion", "La sesión cambió"))
        } else {
            cuenta.getIdToken(false).addOnCompleteListener { tarea ->
                val token = if (tarea.isSuccessful) tarea.result.token else null
                if (token != null && auth.currentUser?.uid == uid) operacion.resume(token)
                else operacion.resumeWithException(FalloFirebaseHttp("sesion", "Sesión de Firebase sin acceso", tarea.exception))
            }
        }
    }

    private suspend fun solicitar(
        ruta: String, uid: String, etag: String?, json: String?, disponible: () -> Boolean,
        nombre: String, intento: Int
    ): Respuesta {
        val inicio = SystemClock.elapsedRealtime()
        val metodo = if (json == null) "GET" else "PUT"
        var codigo: Int? = null
        var enviada = false
        fun diagnostico(categoria: String, error: Throwable? = null) {
            val duracion = SystemClock.elapsedRealtime() - inicio
            // Las excepciones y sus causas pueden incluir la URL autenticada.
            val tipo = (error?.cause ?: error)?.javaClass?.simpleName ?: "-"
            val linea = "op=$nombre metodo=$metodo intento=$intento http=${codigo ?: "-"} ms=$duracion resultado=$categoria excepcion=$tipo"
            if (error == null && codigo == 200) Log.d(TAG_FIREBASE, linea) else Log.w(TAG_FIREBASE, linea)
        }
        try {
            val token = token(uid)
            val respuesta = withContext(Dispatchers.IO) {
                suspendCancellableCoroutine { operacion ->
                    val destino = URL("$urlBase/$ruta.json?auth=${URLEncoder.encode(token, "UTF-8")}")
                    val con = destino.openConnection() as HttpURLConnection
                    operacion.invokeOnCancellation { con.disconnect() }
                    try {
                        operacion.context.ensureActive()
                        if (auth.currentUser?.uid != uid) throw IOException("La sesión cambió")
                        if (!disponible()) throw FalloFirebaseHttp("sin_conexion", "Firebase se desconectó")
                        con.connectTimeout = 6000
                        con.readTimeout = 6000
                        con.instanceFollowRedirects = false
                        con.useCaches = false
                        if (json == null) {
                            con.setRequestProperty("X-Firebase-ETag", "true")
                        } else {
                            val bytes = json.toByteArray(Charsets.UTF_8)
                            con.requestMethod = "PUT"
                            con.doOutput = true
                            con.setFixedLengthStreamingMode(bytes.size)
                            con.setRequestProperty("Content-Type", "application/json")
                            con.setRequestProperty("If-Match", requireNotNull(etag))
                            con.outputStream.use {
                                enviada = true
                                it.write(bytes)
                            }
                        }
                        val estadoHttp = con.responseCode
                        codigo = estadoHttp
                        val cuerpo = if ((estadoHttp == 200 && json == null) ||
                            (estadoHttp == 412 && nombre == "escritura")
                        ) {
                            val flujo = if (estadoHttp == 200) con.inputStream else con.errorStream
                            flujo?.use {
                                val salida = ByteArrayOutputStream()
                                val buffer = ByteArray(2048)
                                while (true) {
                                    operacion.context.ensureActive()
                                    val leidos = it.read(buffer)
                                    if (leidos < 0) break
                                    if (salida.size() + leidos > 8192) throw ProtocolException("Respuesta de Firebase demasiado grande")
                                    salida.write(buffer, 0, leidos)
                                }
                                salida.toString("UTF-8")
                            }.orEmpty()
                        } else {
                            con.errorStream?.close()
                            ""
                        }
                        operacion.resume(Respuesta(estadoHttp, con.getHeaderField("ETag"), cuerpo))
                    } catch (e: IOException) {
                        operacion.resumeWithException(e)
                    } finally {
                        con.disconnect()
                    }
                }
            }
            diagnostico(categoriaHttp(respuesta.codigo))
            return respuesta
        } catch (e: CancellationException) {
            diagnostico("cancelada", e)
            throw e
        } catch (e: FalloFirebaseHttp) {
            diagnostico(e.categoria, e)
            throw e
        } catch (e: IOException) {
            val (categoria, mensaje) = when (e) {
                is SocketTimeoutException -> "timeout" to "Firebase no respondió a tiempo"
                is ProtocolException -> "respuesta_invalida" to "Respuesta de Firebase inválida"
                else -> "error_conexion" to "No se pudo confirmar la comunicación con Firebase"
            }
            diagnostico(categoria, e)
            throw FalloFirebaseHttp(categoria, mensaje, e, enviada && codigo == null)
        }
    }
}
