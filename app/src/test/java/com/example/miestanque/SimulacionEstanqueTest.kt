package com.example.miestanque

import com.example.miestanque.model.*
import com.example.miestanque.repository.interpretarEstado
import org.junit.Assert.*
import org.junit.Test

class SimulacionEstanqueTest {
    private val inicial = simulacionInicial(1000)
    private val lectura = interpretarEstado("""
        {"conectado":true,"edad_ms":120,"distancia_cm":18.5,"porcentaje":46,
        "litros":46,"capacidad_l":100,"estado":"MEDIO","bomba":"OFF","modo":"AUTO"}
    """.trimIndent())

    @Test
    fun volumenYDistanciaSeCalculanConLaCapacidadYElNivel() {
        val nivel = simular(inicial, AccionVirtual.NIVEL, 37.5, 2000)
        val cambio = simular(nivel, AccionVirtual.CAP, 10.4, 3000)
        assertEquals(3.9, cambio.litros, 0.0001)
        assertEquals(20.625, cambio.distanciaCm, 0.0001)
        assertEquals(37.5, cambio.porcentaje, 0.0)
        assertEquals(OrigenEstanque.SIMULACION, cambio.origen)
    }

    @Test
    fun validaLimitesIncluyentesYRechazaNumerosNoFinitos() {
        for (valor in listOf(0.0, 100.0)) assertEquals(
            valor, simular(inicial, AccionVirtual.NIVEL, valor, 2000).porcentaje, 0.0
        )
        for (valor in listOf(-0.1, 100.1, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) { simular(inicial, AccionVirtual.NIVEL, valor, 2000) }
        }
        for (valor in listOf(0.1, 100000.0)) assertTrue(capacidadValida(valor))
        for (valor in listOf(0.09, 100000.01, Double.NaN, Double.NEGATIVE_INFINITY)) {
            assertFalse(capacidadValida(valor))
            assertThrows(IllegalArgumentException::class.java) { simular(inicial, AccionVirtual.CAP, valor, 2000) }
        }
    }

    @Test
    fun clasificaConHisteresisDelFirmware() {
        assertEquals("BAJO", nivelSimulado(20.0, "INICIO"))
        assertEquals("BAJO", nivelSimulado(23.0, "BAJO"))
        assertEquals("MEDIO", nivelSimulado(23.1, "BAJO"))
        assertEquals("MEDIO", nivelSimulado(63.0, "MEDIO"))
        assertEquals("NORMAL", nivelSimulado(63.1, "MEDIO"))
        assertEquals("NORMAL", nivelSimulado(57.0, "NORMAL"))
        assertEquals("MEDIO", nivelSimulado(56.9, "NORMAL"))
    }

    @Test
    fun separaOrigenYNoInvocaHardwareDesdeSimulacion() {
        var fisicos = 0
        var virtuales = 0
        paraOrigen(OrigenEstanque.SIMULACION, { fisicos++ }, { virtuales++ })
        assertEquals(0, fisicos)
        assertEquals(1, virtuales)
        paraOrigen(OrigenEstanque.FISICO, { fisicos++ }, { virtuales++ })
        assertEquals(1, fisicos)
        assertEquals(1, virtuales)
        val fisica = Medicion.fisica(lectura, 5000)!!
        assertEquals(OrigenEstanque.FISICO, fisica.origen)
        assertThrows(IllegalArgumentException::class.java) { simular(fisica, AccionVirtual.ON, null, 5001) }
    }

    @Test
    fun medicionesCaducadasDesconectadasOInvalidasQuedanFueraDelHistorial() {
        assertEquals(4880L, Medicion.fisica(lectura, 5000)!!.capturadaMs)
        assertNull(Medicion.fisica(lectura.copy(edadMs = 3000), 5000))
        assertNull(Medicion.fisica(lectura.copy(conectado = false), 5000))
        assertNull(Medicion.fisica(lectura.copy(porcentaje = null), 5000))
        assertNull(Medicion.fisica(lectura.copy(estado = "ERROR"), 5000))
    }

    @Test
    fun alertasPorTransicionSinDuplicarConsultas() {
        val recuperado = simular(inicial, AccionVirtual.NIVEL, 40.0, 2000)
        assertEquals(listOf(EventoEstanque.NIVEL_BAJO), eventos(recuperado, inicial))
        assertTrue(eventos(inicial, inicial).isEmpty())
        assertEquals(listOf(EventoEstanque.NIVEL_RECUPERADO), eventos(inicial, recuperado))
        val bloqueado = recuperado.copy(rele = "BLOQ")
        assertEquals(listOf(EventoEstanque.RELE_BLOQUEADO), eventos(recuperado, bloqueado))
        assertTrue(eventos(bloqueado, bloqueado).isEmpty())
        assertEquals(listOf(EventoEstanque.ESP32_PERDIDO), eventos(inicial, null, true, false))
        assertTrue(eventos(inicial, null, false, false).isEmpty())
        assertEquals(listOf(EventoEstanque.ESP32_RECUPERADO), eventos(inicial, inicial, false, true))
    }

    @Test
    fun muestreoDescartaDuplicadosYAdmiteCambioOIntervaloDeTreintaSegundos() {
        assertFalse(muestraRelevante(inicial, inicial))
        assertFalse(muestraRelevante(inicial, inicial.copy(capturadaMs = 30999)))
        assertTrue(muestraRelevante(inicial, inicial.copy(capturadaMs = 31000)))
        assertTrue(muestraRelevante(inicial, inicial.copy(capturadaMs = 1001, porcentaje = 5.0)))
        assertFalse(muestraRelevante(inicial, inicial.copy(capturadaMs = 999, porcentaje = 5.0)))
    }

    @Test
    fun ordenesVirtualesRespetanModoYPuntoDeApagado() {
        val manual = simular(inicial, AccionVirtual.ON, null, 2000)
        assertEquals("MANUAL", manual.modo)
        assertEquals("ON", manual.rele)
        val pausa = simular(manual, AccionVirtual.OFF, null, 3000)
        assertEquals("PAUSA", pausa.modo)
        assertEquals("OFF", pausa.rele)
        val automatico = simular(pausa, AccionVirtual.AUTO, null, 4000)
        assertEquals("AUTO", automatico.modo)
        assertEquals("ON", automatico.rele)
        val lleno = simular(automatico, AccionVirtual.NIVEL, 90.0, 5000)
        assertEquals("OFF", lleno.rele)
        assertThrows(IllegalArgumentException::class.java) { simular(lleno, AccionVirtual.ON, null, 6000) }
    }
}
