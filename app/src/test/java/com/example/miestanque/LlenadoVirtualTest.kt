package com.example.miestanque

import com.example.miestanque.model.*
import org.junit.Assert.*
import org.junit.Test

class LlenadoVirtualTest {
    private val inicio = 100_000L

    private fun estado(porcentaje: Double, accion: AccionVirtual = AccionVirtual.AUTO): EstadoVirtual {
        val medicion = simulacionInicial(inicio).copy(
            porcentaje = porcentaje, rele = "OFF", capacidadL = 125.0
        )
        return EstadoVirtual(medicion).cambiar(accion, null, inicio).confirmado(inicio)
    }

    private fun EstadoVirtual.confirmado(ahora: Long) =
        copy(medicion = medicion.copy(sincronizadaMs = ahora))

    private fun EstadoVirtual.tick(ahora: Long, conexionMs: Long = 2_000) =
        cambiar(null, null, ahora, conexionMs)

    @Test
    fun avanzaVeintePuntosPorIntervaloYRecalculaLaMedicion() {
        val auto = estado(10.0)
        assertSame(auto, auto.tick(inicio + 1_999))
        val primero = auto.tick(inicio + 2_000).confirmado(inicio + 2_000)
        assertEquals(30.0, primero.medicion.porcentaje, 0.0)
        assertEquals(37.5, primero.medicion.litros, 0.001)
        assertEquals(22.5, primero.medicion.distanciaCm, 0.001)
        assertEquals("MEDIO", primero.medicion.nivel)
        assertEquals(50.0, primero.tick(inicio + 4_000).medicion.porcentaje, 0.0)
    }

    @Test
    fun terminaExactamenteEnNoventaYVuelveAAuto() {
        val manual = estado(85.0, AccionVirtual.ON)
        assertSame(manual, manual.tick(inicio + 499))
        val fin = manual.tick(inicio + 500).confirmado(inicio + 500)
        assertEquals(90.0, fin.medicion.porcentaje, 0.0)
        assertEquals(112.5, fin.medicion.litros, 0.001)
        assertEquals("OFF", fin.medicion.rele)
        assertEquals("AUTO", fin.medicion.modo)
        assertEquals(0L, fin.venceMs)
        assertSame(fin, fin.tick(inicio + 60_000))
    }

    @Test
    fun offImpideAvanzarEnLaPausaInclusoConEstadoBajo() {
        val manual = estado(5.0, AccionVirtual.ON)
        val pausa = manual.cambiar(AccionVirtual.OFF, null, inicio + 1_000)
        assertEquals("OFF", pausa.medicion.rele)
        assertEquals("PAUSA", pausa.medicion.modo)
        assertSame(pausa, pausa.tick(inicio + 30_999))
        val auto = pausa.tick(inicio + 31_000)
        assertEquals("ON", auto.medicion.rele)
        assertEquals(5.0, auto.medicion.porcentaje, 0.0)
        assertEquals(inicio + 51_000, auto.venceMs)
    }

    @Test
    fun autoMantieneHisteresisEntreVeinteYNoventa() {
        val apagado = estado(20.1)
        assertEquals("OFF", apagado.medicion.rele)
        val bajo = apagado.cambiar(AccionVirtual.NIVEL, 20.0, inicio + 100)
        assertEquals("ON", bajo.medicion.rele)
        val intermedio = bajo.cambiar(AccionVirtual.NIVEL, 75.0, inicio + 200)
        assertEquals("ON", intermedio.medicion.rele)
        assertEquals(bajo.venceMs, intermedio.venceMs)
        val alto = intermedio.cambiar(AccionVirtual.NIVEL, 95.0, inicio + 300)
        assertEquals("OFF", alto.medicion.rele)
        assertEquals(95.0, alto.medicion.porcentaje, 0.0)
        assertEquals("OFF", alto.cambiar(AccionVirtual.NIVEL, 21.0, inicio + 400).medicion.rele)
    }

    @Test
    fun venceElManualYElMaximoAutomaticoActivaBloqueo() {
        val manual = estado(30.0, AccionVirtual.ON)
        assertEquals("MANUAL", manual.tick(inicio + 14_999, 0).medicion.modo)
        val vencido = manual.tick(inicio + 15_000, 0)
        assertEquals("AUTO", vencido.medicion.modo)
        assertEquals("OFF", vencido.medicion.rele)
        assertEquals(30.0, vencido.medicion.porcentaje, 0.0)

        val auto = estado(20.0)
        val bloqueado = auto.tick(inicio + 20_000, 0)
        assertEquals("BLOQ", bloqueado.medicion.rele)
        assertEquals(inicio + 50_000, bloqueado.bloqueoHastaMs)
        assertThrows(IllegalArgumentException::class.java) {
            bloqueado.cambiar(AccionVirtual.ON, null, inicio + 21_000)
        }
        val pausa = bloqueado.cambiar(AccionVirtual.OFF, null, inicio + 21_000)
        assertEquals(bloqueado.bloqueoHastaMs, pausa.bloqueoHastaMs)
        assertEquals("BLOQ", bloqueado.tick(inicio + 49_999).medicion.rele)
        assertEquals("ON", bloqueado.tick(inicio + 50_000).medicion.rele)
        assertEquals("OFF", bloqueado.cambiar(AccionVirtual.NIVEL, 90.0, inicio + 21_000).medicion.rele)
    }

    @Test
    fun clientesCompartenElIntervaloTrasEscrituraCondicional() {
        val compartido = estado(0.0)
        val candidatoA = compartido.tick(inicio + 2_000)
        val candidatoB = compartido.tick(inicio + 2_000)
        assertEquals(candidatoA, candidatoB)
        // ETag acepta A. B recibe 412 y vuelve a calcular con el estado confirmado.
        val confirmado = candidatoA.confirmado(inicio + 2_200)
        assertSame(confirmado, confirmado.tick(inicio + 2_200))
        assertSame(confirmado, confirmado.tick(inicio + 4_199))
        assertEquals(40.0, confirmado.tick(inicio + 4_200).medicion.porcentaje, 0.0)
        val pausa = confirmado.cambiar(AccionVirtual.OFF, null, inicio + 4_200).confirmado(inicio + 4_200)
        assertSame(pausa, pausa.tick(inicio + 4_200))
    }

    @Test
    fun reconexionConsultaPrimeroYNoAcumulaIncrementosOffline() {
        val manual = estado(10.0, AccionVirtual.ON)
        assertSame(manual, manual.tick(inicio + 8_000, 0))
        assertSame(manual, manual.tick(inicio + 9_999, 1_999))
        assertEquals(30.0, manual.tick(inicio + 10_000, 2_000).medicion.porcentaje, 0.0)
        val auto = estado(20.0)
        val bloqueado = auto.tick(inicio + 21_000, 0)
        assertEquals(20.0, bloqueado.medicion.porcentaje, 0.0)
        assertEquals("BLOQ", bloqueado.medicion.rele)
        assertEquals(inicio + 50_000, bloqueado.bloqueoHastaMs)
        val tardio = auto.tick(inicio + 120_000, 0)
        assertEquals(20.0, tardio.medicion.porcentaje, 0.0)
        assertEquals("ON", tardio.medicion.rele)
        assertEquals(inicio + 140_000, tardio.venceMs)
    }

    @Test
    fun migraUnaMedicionSinTemporizadoresSinAvanzarElNivel() {
        val anterior = estado(40.0, AccionVirtual.ON).medicion
        val migrado = EstadoVirtual(anterior).normalizar(inicio + 60_000)
        assertEquals(inicio + 75_000, migrado.venceMs)
        assertSame(migrado, migrado.tick(inicio + 60_000, conexionMs = 0))
        assertEquals(40.0, migrado.medicion.porcentaje, 0.0)
    }

    @Test
    fun soloAceptaMedicionesDelOrigenSimulacion() {
        assertThrows(IllegalArgumentException::class.java) {
            EstadoVirtual(estado(50.0).medicion.copy(origen = OrigenEstanque.FISICO))
        }
    }

    @Test
    fun tomaMuestrasEspaciadasYRegistraTransiciones() {
        val base = estado(0.0).copy(ultimaMuestraMs = inicio)
        val primero = base.tick(inicio + 2_000).confirmado(inicio + 2_000)
        assertFalse(primero.guardarMuestra(base, null, inicio + 2_000))
        val segundo = primero.tick(inicio + 4_000).confirmado(inicio + 4_000)
        assertTrue(segundo.guardarMuestra(primero, null, inicio + 4_000))
        assertEquals(listOf(EventoEstanque.NIVEL_RECUPERADO), eventos(primero.medicion, segundo.medicion))
        assertTrue(eventos(segundo.medicion, segundo.medicion).isEmpty())
        val tercero = segundo.tick(inicio + 6_000)
        assertTrue(tercero.guardarMuestra(segundo, null, inicio + 6_000))
    }
}
