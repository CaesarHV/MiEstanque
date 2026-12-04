package com.example.miestanque

import android.content.Intent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.miestanque.ui.components.BarraNavegacion
import com.example.miestanque.ui.theme.*

class ConfiguracionActivity : ActivityPrivada() {
    override fun mostrarPantalla() {
        enableEdgeToEdge()
        setContent {
            MiEstanqueTheme {
                key(uidSesion, origen) {
                    val pantalla = recordarPantalla(origen, dashboard = false)
                    val conexion = pantalla.fisica
                    ControlesModo(pantalla) { enviar, _ ->
                        var capacidad by remember { mutableStateOf("") }
                        var confirmarCapacidad by remember { mutableStateOf<Double?>(null) }
                        var cerrarSesion by remember { mutableStateOf(false) }
                        val valor = capacidad.trim().replace(',', '.')
                        val propuesta = valor.takeIf { it.matches(Regex("[0-9]+(\\.[0-9]{1,2})?")) }
                            ?.toDoubleOrNull()?.takeIf { it in 0.1..100000.0 }

                        Column(Modifier.fillMaxSize().background(FondoClaro).safeDrawingPadding()) {
                            Column(Modifier.padding(horizontal = 20.dp)) {
                                Text("Configuración", style = MaterialTheme.typography.headlineMedium)
                                SelectorOrigen(origen, ::elegirOrigen)
                            }
                            Column(
                                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                EstadoFirebase(pantalla.nube)
                                conexion?.let { Text(it.descripcion) }
                                if (conexion != null && conexion.habilitada && !conexion.permiso) {
                                    BotonPermisoRed { conexion.permiso = it }
                                }
                                Card(colors = CardDefaults.cardColors(containerColor = Blanco)) {
                                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Capacidad del estanque", style = MaterialTheme.typography.titleMedium)
                                        val actual = pantalla.capacidad
                                        Text(actual?.let { "Actual · ${numeroLocal(it, 2)} L" } ?: "Capacidad actual sin confirmar")
                                        OutlinedTextField(
                                            value = capacidad,
                                            onValueChange = { capacidad = it },
                                            label = { Text("Nueva capacidad (L)") },
                                            supportingText = { Text("De 0,1 a 100.000 L, con hasta dos decimales") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            enabled = !pantalla.ocupado,
                                            isError = capacidad.isNotBlank() && propuesta == null
                                        )
                                        Text(if (pantalla.simulada) "La capacidad virtual se comparte con los dispositivos de esta cuenta." else "El Arduino guarda la capacidad en memoria y vuelve a 1 L cuando se reinicia.")
                                        Button(
                                            enabled = propuesta != null && pantalla.controlDisponible && !pantalla.ocupado,
                                            onClick = { confirmarCapacidad = propuesta }
                                        ) { Text("Aplicar capacidad") }
                                        if (pantalla.ocupado) Text(if (pantalla.simulada) "Esperando confirmación de Firebase…" else "Esperando respuesta y telemetría…")
                                        pantalla.mensaje?.let { Text(it) }
                                    }
                                }
                                Card(colors = CardDefaults.cardColors(containerColor = Blanco)) {
                                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Parámetros del firmware", style = MaterialTheme.typography.titleMedium)
                                        Text("Distancia al fondo 30 cm · Nivel máximo 5 cm")
                                        Text("Nivel bajo hasta 20 % · Nivel normal sobre 60 % · Histéresis 3 puntos")
                                        Text("Relé en automático · Enciende hasta 20 % y se apaga al alcanzar 90 %")
                                        Text("Llenado manual 15 s · Pausa 30 s · Máximo automático 20 s · Bloqueo 30 s")
                                    }
                                }
                                if (!pantalla.simulada) OutlinedButton(onClick = {
                                    if (sesionVigente()) startActivity(Intent(this@ConfiguracionActivity, VinculacionActivity::class.java))
                                }) { Text("Vinculación Wi-Fi") }
                                OutlinedButton(onClick = { cerrarSesion = true }) { Text("Cerrar sesión") }
                            }
                            BarraNavegacion(seleccion = "Ajustes")
                        }

                        confirmarCapacidad?.let { nueva ->
                            AlertDialog(
                                onDismissRequest = { confirmarCapacidad = null },
                                title = { Text("Confirmar capacidad") },
                                text = { Text("¿Aplicar ${numeroLocal(nueva, 2)} L al estanque?") },
                                confirmButton = {
                                    TextButton(enabled = !pantalla.ocupado && pantalla.controlDisponible, onClick = {
                                        confirmarCapacidad = null
                                        if (sesionVigente()) enviar(SolicitudEstanque("CAP", nueva))
                                    }) { Text("Confirmar") }
                                },
                                dismissButton = { TextButton(onClick = { confirmarCapacidad = null }) { Text("Cancelar") } }
                            )
                        }

                        if (cerrarSesion) {
                            AlertDialog(
                                onDismissRequest = { cerrarSesion = false },
                                title = { Text("Cerrar sesión") },
                                text = { Text("¿Quieres cerrar tu sesión de MiEstanque?") },
                                confirmButton = {
                                    TextButton(onClick = {
                                        cerrarSesionPrivada()
                                    }) { Text("Cerrar sesión") }
                                },
                                dismissButton = { TextButton(onClick = { cerrarSesion = false }) { Text("Cancelar") } }
                            )
                        }
                    }
                }
            }
        }
    }
}
