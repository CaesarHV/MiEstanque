package com.example.miestanque

import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.miestanque.ui.components.BarraNavegacion
import com.example.miestanque.ui.theme.*

class HistorialActivity : ActivityPrivada() {
    override fun mostrarPantalla() {
        enableEdgeToEdge()
        setContent {
            MiEstanqueTheme {
                key(uidSesion, origen) {
                    val nube = recordarNube(origen, "historial", leerEstado = false)
                    Column(Modifier.fillMaxSize().background(FondoClaro).safeDrawingPadding()) {
                        Column(Modifier.padding(horizontal = 16.dp)) {
                            Text("Historial de mediciones", style = MaterialTheme.typography.headlineSmall)
                            SelectorOrigen(origen, ::elegirOrigen)
                            EstadoFirebase(nube)
                        }
                        Column(
                            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) { ListaRegistros(nube, "historial") }
                        BarraNavegacion(seleccion = "")
                    }
                }
            }
        }
    }
}
