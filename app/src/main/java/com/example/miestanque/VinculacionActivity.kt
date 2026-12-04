package com.example.miestanque

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.miestanque.repository.EstanqueWifiClient
import com.example.miestanque.model.OrigenEstanque
import com.example.miestanque.ui.theme.*
import java.io.IOException

class VinculacionActivity : ActivityPrivada() {
    override fun mostrarPantalla() {
        enableEdgeToEdge()
        setContent {
            MiEstanqueTheme {
                val conexion = remember { ConexionEstanque() }
                var comprobar by remember { mutableStateOf(false) }
                var mensaje by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(comprobar) {
                    if (!comprobar) return@LaunchedEffect
                    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        try {
                            EstanqueWifiClient.obtenerEstado(applicationContext)
                            if (sesionVigente()) {
                                guardarVinculacion(uidSesion)
                                elegirOrigen(OrigenEstanque.FISICO)
                                abrirDestinoSesion(uidSesion)
                            }
                        } catch (_: IOException) {
                            mensaje = "No se pudo comunicar con el ESP32. Comprueba que el teléfono sigue conectado a MiEstanque."
                        } finally {
                            comprobar = false
                        }
                    }
                }

                Column(
                    Modifier.fillMaxSize().background(FondoClaro).safeDrawingPadding().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Vincular estanque", style = MaterialTheme.typography.headlineMedium)
                    Card(colors = CardDefaults.cardColors(containerColor = Blanco)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Red Wi-Fi MiEstanque", style = MaterialTheme.typography.titleMedium)
                            Text("Abre los ajustes Wi-Fi, conecta el teléfono a MiEstanque y vuelve para comprobar la comunicación. Si Android indica que la red no tiene Internet, elige permanecer conectado.")
                            OutlinedButton(
                                enabled = !comprobar,
                                onClick = { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
                            ) { Text("Abrir ajustes Wi-Fi") }
                            if (conexion.habilitada) {
                                if (requierePermisoRed() && !conexion.permiso) {
                                    BotonPermisoRed { concedido ->
                                        conexion.permiso = concedido
                                        mensaje = if (concedido) null else "Concede el permiso de red local para comprobar la conexión."
                                    }
                                }
                                Button(
                                    enabled = !comprobar,
                                    onClick = {
                                        if (requierePermisoRed()) {
                                            mensaje = "Permite el acceso a la red local para comprobar la conexión."
                                        } else {
                                            mensaje = null
                                            comprobar = true
                                        }
                                    }
                                ) { Text(if (comprobar) "Comprobando…" else "Comprobar y vincular") }
                            } else {
                                Text(conexion.descripcion)
                            }
                            mensaje?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    OutlinedButton(onClick = {
                        elegirOrigen(OrigenEstanque.SIMULACION)
                        abrirDestinoSesion(uidSesion)
                    }) { Text("Usar modo simulación") }
                    TextButton(onClick = {
                        cerrarSesionPrivada()
                    }) { Text("Cerrar sesión") }
                }
            }
        }
    }

    private fun requierePermisoRed() = !permisoRed()
}
