package com.example.miestanque.repository

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class FirebaseHttp(private val auth: FirebaseAuth, private val urlBase: String) {
    data class Respuesta(val codigo: Int, val etag: String?, val cuerpo: String)

    suspend fun consultar(ruta: String, uid: String): Respuesta = solicitar(ruta, uid, null, null)
    suspend fun guardar(
        ruta: String, uid: String, etag: String, json: String, disponible: () -> Boolean = { true }
    ): Respuesta = solicitar(ruta, uid, etag, json, disponible)

    private suspend fun token(uid: String): String = suspendCancellableCoroutine { operacion ->
        val cuenta = auth.currentUser?.takeIf { it.uid == uid }
        if (cuenta == null) {
            operacion.resumeWithException(IOException("La sesión cambió"))
        } else {
            cuenta.getIdToken(false).addOnCompleteListener { tarea ->
                val token = if (tarea.isSuccessful) tarea.result.token else null
                if (token != null && auth.currentUser?.uid == uid) operacion.resume(token)
                else operacion.resumeWithException(IOException("Sesión de Firebase sin acceso"))
            }
        }
    }

    private suspend fun solicitar(
        ruta: String, uid: String, etag: String?, json: String?, disponible: () -> Boolean = { true }
    ): Respuesta {
        val token = token(uid)
        return withContext(Dispatchers.IO) {
            suspendCancellableCoroutine { operacion ->
                val destino = URL("$urlBase/$ruta.json?auth=${URLEncoder.encode(token, "UTF-8")}")
                val con = destino.openConnection() as HttpURLConnection
                operacion.invokeOnCancellation { con.disconnect() }
                try {
                    operacion.context.ensureActive()
                    if (auth.currentUser?.uid != uid) throw IOException("La sesión cambió")
                    if (!disponible()) throw IOException("Firebase se desconectó")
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
                        con.outputStream.use { it.write(bytes) }
                    }
                    val codigo = con.responseCode
                    val cuerpo = if (codigo == 200 || codigo == 412) {
                        val flujo = if (codigo == 200) con.inputStream else con.errorStream
                        flujo?.use {
                            val salida = ByteArrayOutputStream()
                            val buffer = ByteArray(2048)
                            while (true) {
                                operacion.context.ensureActive()
                                val leidos = it.read(buffer)
                                if (leidos < 0) break
                                if (salida.size() + leidos > 8192) throw IOException("Respuesta de Firebase demasiado grande")
                                salida.write(buffer, 0, leidos)
                            }
                            salida.toString("UTF-8")
                        }.orEmpty()
                    } else {
                        con.errorStream?.close()
                        ""
                    }
                    operacion.resume(Respuesta(codigo, con.getHeaderField("ETag"), cuerpo))
                } catch (_: IOException) {
                    // Las excepciones de la capa HTTP pueden incluir la URL autenticada.
                    operacion.resumeWithException(IOException("No se pudo confirmar la comunicación con Firebase"))
                } finally {
                    con.disconnect()
                }
            }
        }
    }
}
