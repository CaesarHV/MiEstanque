package com.example.miestanque

import android.content.Intent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.miestanque.model.VELOCIDAD_VIRTUAL
import com.example.miestanque.ui.components.*
import com.example.miestanque.ui.theme.*

class DashboardActivity : ActivityPrivada() {
    override fun mostrarPantalla() {
        enableEdgeToEdge()
        setContent {
            MiEstanqueTheme {
                key(uidSesion, origen) {
                    val pantalla = recordarPantalla(origen, dashboard = true)
                    val fisica = pantalla.fisica
                    val vigente = pantalla.lecturaFisica
                    val real = vigente?.takeIf { it.sensorValido }
                    val virtual = pantalla.medicionVirtual

                    ControlesModo(pantalla) { enviar, guardarMuestra ->
                        Column(Modifier.fillMaxSize().background(FondoClaro).safeDrawingPadding()) {
                            Column(Modifier.fillMaxWidth().background(AzulOscuro).padding(16.dp)) {
                                Text("Estanque casa", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Blanco)
                                SelectorOrigen(origen, ::elegirOrigen)
                                fisica?.let { Text(it.descripcion, color = TextoClaro) }
                            }
                            Column(
                                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                EstadoFirebase(pantalla.nube)
                                if (fisica != null && !vinculacionCompleta(uidSesion)) {
                                    OutlinedButton(onClick = {
                                        startActivity(Intent(this@DashboardActivity, VinculacionActivity::class.java))
                                    }) { Text("Vincular ESP32") }
                                }
                                if (fisica != null && fisica.habilitada && !fisica.permiso) {
                                    BotonPermisoRed { fisica.permiso = it }
                                }
                                TarjetaNivel(
                                    virtual?.porcentaje ?: real?.porcentaje,
                                    virtual?.litros ?: real?.litros, pantalla.capacidad,
                                    virtual?.nivel ?: when {
                                        vigente != null && !vigente.sensorValido && vigente.estado != "INICIO" -> "ERROR"
                                        else -> vigente?.estado
                                    }
                                )
                                if (pantalla.simulada) ControlNivelVirtual(pantalla, enviar, guardarMuestra)
                                TarjetaBomba(
                                    pantalla.rele, pantalla.modo,
                                    habilitado = pantalla.controlDisponible,
                                    ocupado = pantalla.ocupado,
                                    mensaje = pantalla.mensaje,
                                    simulada = pantalla.simulada,
                                    estadoVirtual = if (pantalla.simulada) when {
                                        !pantalla.nube.conectada -> "Simulación suspendida por falta de conexión"
                                        !pantalla.nube.simulacionEnLinea() -> "Esperando el reloj de Firebase"
                                        pantalla.nube.falloSimulacion != null -> "Simulación suspendida"
                                        virtual == null -> "Relé virtual sin estado actual"
                                        virtual.rele == "BLOQ" -> "Bloqueo de seguridad"
                                        virtual.modo == "PAUSA" -> "Pausa · relé virtual apagado"
                                        virtual.rele == "ON" -> "Llenado virtual en progreso"
                                        virtual.porcentaje >= 90 -> "Llenado completado · relé virtual apagado"
                                        else -> "Relé virtual apagado"
                                    } else null,
                                    velocidadVirtual = if (pantalla.simulada)
                                        "Velocidad simulada · ${VELOCIDAD_VIRTUAL.toInt()} puntos porcentuales por segundo"
                                    else null,
                                    onComando = { if (sesionVigente()) enviar(SolicitudEstanque(it)) }
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    TarjetaMedicion(
                                        titulo = if (pantalla.simulada) "Distancia virtual" else "Distancia del Grove",
                                        valor = (virtual?.distanciaCm ?: real?.distanciaCm)
                                            ?.let { "${numeroLocal(it, 1)} cm" } ?: "—",
                                        modifier = Modifier.weight(1f)
                                    )
                                    TarjetaMedicion(
                                        titulo = if (pantalla.simulada) "Captura" else "Antigüedad",
                                        valor = virtual?.let { fechaRegistro(it.capturadaMs) }
                                            ?: fisica?.edadMs?.let { "${numeroLocal(it / 1000.0, 1)} s" } ?: "—",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                OutlinedButton(onClick = {
                                    startActivity(Intent(this@DashboardActivity, HistorialActivity::class.java))
                                }) { Text("Historial de mediciones") }
                            }
                            BarraNavegacion(seleccion = "Inicio")
                        }
                    }
                }
            }
        }
    }
}
