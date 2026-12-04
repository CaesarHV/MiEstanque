package com.example.miestanque.repository

import kotlinx.coroutines.delay
import java.io.IOException

internal data class CambioCondicional<T>(
    val datos: T,
    val confirmadoEn: (T) -> Boolean
)

internal suspend fun <T> actualizarCondicional(
    explicita: Boolean,
    leer: suspend (Int) -> Pair<String, T>,
    preparar: (T) -> CambioCondicional<T>?,
    escribir: suspend (Int, String, T) -> Int,
    confirmado: suspend (T) -> Unit
): Boolean {
    for (intento in 1..(if (explicita) 4 else 1)) {
        val (etag, actual) = leer(intento)
        val cambio = preparar(actual) ?: return false

        suspend fun verificar(causa: IOException) {
            val coincide = try {
                cambio.confirmadoEn(leer(intento).second)
            } catch (e: IOException) {
                causa.addSuppressed(e)
                false
            }
            if (!coincide) throw causa
        }

        val codigo = try {
            escribir(intento, etag, cambio.datos)
        } catch (e: FalloFirebaseHttp) {
            if (!e.escrituraIncierta) throw e
            verificar(e)
            200
        }
        when (codigo) {
            200 -> Unit
            412 -> {
                if (!explicita) return false
                if (intento < 4) delay(100L * intento)
                continue
            }
            in 500..599 -> verificar(errorHttp(codigo))
            else -> throw errorHttp(codigo)
        }
        confirmado(cambio.datos)
        return true
    }
    throw IOException("Hubo cambios simultáneos. Vuelve a intentarlo")
}

internal fun errorHttp(codigo: Int): IOException = IOException(when (codigo) {
    400 -> "Firebase rechazó la solicitud (HTTP 400)"
    401, 403 -> "Firebase rechazó el acceso. Revisa la sesión y las reglas (HTTP $codigo)"
    429 -> "Firebase limitó las solicitudes (HTTP 429)"
    in 500..599 -> "Firebase devolvió un error de servidor (HTTP $codigo)"
    else -> "Respuesta inesperada de Firebase (HTTP $codigo)"
})
