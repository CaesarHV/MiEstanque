package com.example.miestanque

import com.example.miestanque.model.*
import com.example.miestanque.repository.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class ConcurrenciaSimulacionTest {
    private val inicio = 100_000L

    private fun estado(nivel: Double) = EstadoVirtual(simulacionInicial(inicio))
        .cambiar(AccionVirtual.NIVEL, nivel, inicio)

    private inner class Servidor(var estado: EstadoVirtual) {
        var version = 0
        var lecturas = 0
        var escrituras = 0
        var confirmaciones = 0
        var ahora = inicio + 2_000
        var antesDeEscribir: suspend () -> Unit = {}
        var fallo: FalloFirebaseHttp? = null
        var aplicarAntesDeFallar = false
        val enviados = mutableListOf<String>()

        suspend fun cambiar(accion: AccionVirtual? = null, valor: Double? = null): Boolean =
            actualizarCondicional(
                explicita = accion != null,
                leer = { lecturas++; version.toString() to estado },
                preparar = { anterior ->
                    val cambio = anterior.cambiar(accion, valor, ahora, 2_000)
                    if (cambio === anterior) null else CambioCondicional(cambio) {
                        it.copy(medicion = it.medicion.copy(sincronizadaMs = null)) == cambio
                    }
                },
                escribir = { _, etag, datos ->
                    enviados.add(etag)
                    antesDeEscribir()
                    if (etag != version.toString()) 412 else {
                        if (aplicarAntesDeFallar || fallo == null) {
                            escrituras++
                            version++
                            estado = datos.copy(medicion = datos.medicion.copy(sincronizadaMs = ahora))
                        }
                        fallo?.let { throw it }
                        200
                    }
                },
                confirmado = { confirmaciones++ }
            )
    }

    @Test
    fun completadoConservaMetadatosYNoEscribeAlRecibirElEstado() = runBlocking {
        val completo = estado(90.0)
        val servidor = Servidor(completo)
        repeat(3) {
            assertFalse(requiereAvanceVirtual(servidor.estado.medicion))
            assertFalse(servidor.cambiar())
        }
        assertTrue(servidor.enviados.isEmpty())
        assertSame(completo, servidor.estado)
    }

    @Test
    fun enviaEtagLeidoYConfirmaCapacidad() = runBlocking {
        val servidor = Servidor(estado(90.0))
        assertTrue(servidor.cambiar(AccionVirtual.CAP, 3.0))
        assertEquals(listOf("0"), servidor.enviados)
        assertEquals(2.7, servidor.estado.medicion.litros, 0.0001)
        assertEquals(1, servidor.confirmaciones)
    }

    @Test
    fun capacidadTras412ConservaAvanceDeOtroCliente() = runBlocking {
        val servidor = Servidor(estado(10.0))
        servidor.antesDeEscribir = {
            servidor.antesDeEscribir = {}
            assertTrue(servidor.cambiar())
        }
        assertTrue(servidor.cambiar(AccionVirtual.CAP, 4.0))
        assertEquals(listOf("0", "0", "1"), servidor.enviados)
        assertEquals(30.0, servidor.estado.medicion.porcentaje, 0.0)
        assertEquals(1.2, servidor.estado.medicion.litros, 0.0001)
    }

    @Test
    fun dosClientesSoloAplicanUnIncrementoPorIntervalo() = runBlocking {
        val servidor = Servidor(estado(10.0))
        val leido = CompletableDeferred<Unit>()
        val listo = CompletableDeferred<Unit>()
        servidor.antesDeEscribir = {
            servidor.antesDeEscribir = {}
            leido.complete(Unit)
            listo.await()
        }
        val clienteA = async { servidor.cambiar() }
        leido.await()
        assertTrue(servidor.cambiar())
        listo.complete(Unit)
        assertFalse(clienteA.await())
        assertFalse(servidor.cambiar())
        assertEquals(1, servidor.escrituras)
        assertEquals(30.0, servidor.estado.medicion.porcentaje, 0.0)
    }

    @Test
    fun detenerInvalidaElAvanceQueEstabaEnCurso() = runBlocking {
        val servidor = Servidor(estado(10.0))
        servidor.antesDeEscribir = {
            servidor.antesDeEscribir = {}
            assertTrue(servidor.cambiar(AccionVirtual.OFF))
        }
        assertFalse(servidor.cambiar())
        assertFalse(servidor.cambiar())
        assertEquals("PAUSA", servidor.estado.medicion.modo)
        assertEquals("OFF", servidor.estado.medicion.rele)
        assertEquals(10.0, servidor.estado.medicion.porcentaje, 0.0)
    }

    @Test
    fun timeoutSinEscrituraConfirmadaNoRepiteElPut() = runBlocking {
        val base = estado(90.0)
        val servidor = Servidor(base)
        val error = FalloFirebaseHttp("timeout", "Sin respuesta", escrituraIncierta = true)
        servidor.fallo = error
        try {
            servidor.cambiar(AccionVirtual.CAP, 4.0)
            fail("El cambio debía quedar sin confirmar")
        } catch (e: IOException) {
            assertSame(error, e)
        }
        assertSame(base, servidor.estado)
        assertEquals(2, servidor.lecturas)
        assertEquals(1, servidor.enviados.size)
        assertEquals(0, servidor.confirmaciones)
    }

    @Test
    fun timeoutTrasEscrituraAceptadaSeConfirmaConUnaLectura() = runBlocking {
        val servidor = Servidor(estado(90.0))
        servidor.fallo = FalloFirebaseHttp("timeout", "Sin respuesta", escrituraIncierta = true)
        servidor.aplicarAntesDeFallar = true
        assertTrue(servidor.cambiar(AccionVirtual.CAP, 4.0))
        assertEquals(2, servidor.lecturas)
        assertEquals(1, servidor.enviados.size)
        assertEquals(1, servidor.confirmaciones)
        assertEquals(4.0, servidor.estado.medicion.capacidadL, 0.0)
    }
}
