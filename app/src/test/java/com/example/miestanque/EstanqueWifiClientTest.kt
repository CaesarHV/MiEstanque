package com.example.miestanque

import com.example.miestanque.repository.interpretarComando
import com.example.miestanque.repository.interpretarEstado
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class EstanqueWifiClientTest {
    private val valido = """
        {"conectado":true,"edad_ms":928,"distancia_cm":182.1,"porcentaje":0,
        "litros":0,"capacidad_l":1,"estado":"BAJO","bomba":"ON","modo":"AUTO"}
    """.trimIndent()

    @Test
    fun ceroEsUnaMedicionReal() {
        val estado = interpretarEstado(valido)
        assertTrue(estado.vigente())
        assertTrue(estado.sensorValido)
        assertEquals(928L, estado.edadMs)
        assertEquals(182.1, estado.distanciaCm!!, 0.001)
        assertEquals(0.0, estado.porcentaje!!, 0.0)
        assertEquals(0.0, estado.litros!!, 0.0)
        assertEquals(1.0, estado.capacidadL!!, 0.0)
        assertEquals("ON", estado.bomba)
    }

    @Test
    fun espRespondeAntesDeRecibirTelemetria() {
        val estado = interpretarEstado("""
            {"conectado":false,"edad_ms":0,"distancia_cm":-1,"porcentaje":-1,
            "litros":-1,"capacidad_l":-1,"estado":"INICIO","bomba":"OFF","modo":"AUTO"}
        """.trimIndent())
        assertFalse(estado.conectado)
        assertFalse(estado.vigente())
        assertFalse(estado.tieneLectura)
        assertNull(estado.capacidadL)
    }

    @Test
    fun arduinoDesconectadoConUltimaMedicion() {
        val estado = interpretarEstado(valido.replace("true", "false").replace("928", "5530"))
        assertFalse(estado.vigente())
        assertTrue(estado.tieneLectura)
        assertEquals(5530L, estado.edadMs)
    }

    @Test
    fun caducaExactamenteAlCumplirTresSegundos() {
        val estado = interpretarEstado(valido)
        assertTrue(estado.vigente(2999))
        assertFalse(estado.vigente(3000))
        assertFalse(interpretarEstado(valido.replace("928", "3000")).vigente())
    }

    @Test
    fun sensorInvalidoConArduinoConectado() {
        val estado = interpretarEstado("""
            {"conectado":true,"edad_ms":50,"distancia_cm":-1,"porcentaje":-1,
            "litros":-1,"capacidad_l":1,"estado":"ERROR","bomba":"OFF","modo":"AUTO"}
        """.trimIndent())
        assertTrue(estado.vigente())
        assertFalse(estado.sensorValido)
        assertNull(estado.distanciaCm)
        assertNull(estado.porcentaje)
        assertNull(estado.litros)
    }

    @Test
    fun jsonFueraDeContratoSeRechaza() {
        val ejemplos = listOf(
            valido.replace("182.1", "401"),
            valido.replace("182.1", "1e999"),
            valido.replace("182.1", "NaN"),
            valido.replace("928", "-1"),
            valido.replace("928", "20.5"),
            valido.replace("\"porcentaje\":0", "\"porcentaje\":101"),
            valido.replace("\"litros\":0", "\"litros\":2"),
            valido.replace("\"capacidad_l\":1", "\"capacidad_l\":\"1\""),
            valido.replace("\"estado\":\"BAJO\"", "\"estado\":\"ALTO\""),
            valido.replace("\"edad_ms\":928,", ""),
            valido + "{}"
        )
        for (lectura in ejemplos) {
            assertThrows(lectura, IOException::class.java) { interpretarEstado(lectura) }
        }
    }

    @Test
    fun interpretaConfirmacionYRechazosDelFirmware() {
        val correcto = interpretarComando(200, """{"ok":true,"respuesta":"R;OK;CAP"}""", "CAP")
        assertTrue(correcto.ok)
        val rechazos = mapOf(409 to "BLOQUEADA", 401 to "TOKEN", 429 to "LIMITE", 400 to "RANGO", 504 to "SIN_RESPUESTA")
        for ((http, codigo) in rechazos) {
            val resultado = interpretarComando(http, """{"ok":false,"respuesta":"R;ERR;$codigo"}""", "ON")
            assertFalse(resultado.ok)
            assertEquals(codigo, resultado.codigo)
        }
    }

    @Test(expected = IOException::class)
    fun rechazaAckDeUnComandoDistinto() {
        interpretarComando(200, """{"ok":true,"respuesta":"R;OK;OFF"}""", "ON")
    }
}
