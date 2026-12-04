package com.example.miestanque

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.miestanque.model.OrigenEstanque
import com.example.miestanque.repository.ColaMediciones
import com.example.miestanque.repository.RegistroPendiente
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ColaMedicionesTest {
    @Test
    fun conservaPendientesAlReabrirYAislaUidYOrigen() {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        val nombre = "prueba_colas_${UUID.randomUUID()}.db"
        val simulada = RegistroPendiente("historial", 1000L, """{"origen":"SIMULACION"}""")
        val fisica = RegistroPendiente("historial", 2000L, """{"origen":"FISICO"}""")
        val ajena = RegistroPendiente("alertas", 3000L, """{"origen":"SIMULACION"}""")
        try {
            ColaMediciones(contexto, nombre).use { cola ->
                cola.guardar("pruebaA", OrigenEstanque.SIMULACION, listOf(simulada))
                cola.guardar("pruebaA", OrigenEstanque.FISICO, listOf(fisica))
                cola.guardar("pruebaB", OrigenEstanque.SIMULACION, listOf(ajena))
            }

            ColaMediciones(contexto, nombre).use { cola ->
                assertEquals(listOf(simulada), cola.consultar("pruebaA", OrigenEstanque.SIMULACION, true))
                assertEquals(listOf(fisica), cola.consultar("pruebaA", OrigenEstanque.FISICO, true))
                assertEquals(listOf(ajena), cola.consultar("pruebaB", OrigenEstanque.SIMULACION, true))
                assertTrue(cola.consultar("pruebaB", OrigenEstanque.FISICO, true).isEmpty())
                cola.quitar("pruebaB", simulada.id)
                assertEquals(listOf(simulada), cola.consultar("pruebaA", OrigenEstanque.SIMULACION, false))
                cola.quitar("pruebaA", simulada.id)
                assertTrue(cola.consultar("pruebaA", OrigenEstanque.SIMULACION, false).isEmpty())
            }
        } finally {
            contexto.deleteDatabase(nombre)
        }
    }
}
