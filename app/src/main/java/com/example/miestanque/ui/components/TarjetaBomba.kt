package com.example.miestanque.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.miestanque.ui.theme.*

@Composable
fun TarjetaBomba(
    bomba: String?,
    modo: String?,
    habilitado: Boolean,
    ocupado: Boolean,
    mensaje: String?,
    simulada: Boolean = false,
    estadoVirtual: String? = null,
    velocidadVirtual: String? = null,
    onComando: (String) -> Unit
) {
    var pendiente by remember { mutableStateOf<String?>(null) }
    val encendido = bomba == "ON"
    val colorTexto = if (encendido) Blanco else TextoPrincipal
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = if (encendido) AzulOscuro else Blanco),
        border = BorderStroke(1.dp, BordeClaro)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                estadoVirtual ?: when (bomba) {
                    "ON" -> "Relé encendido"
                    "OFF" -> "Relé apagado"
                    "BLOQ" -> "Relé bloqueado"
                    else -> "Relé sin estado actual"
                },
                color = colorTexto, fontSize = 18.sp, fontWeight = FontWeight.Bold
            )
            Text(
                when (modo) {
                    "AUTO" -> "Modo automático"
                    "MANUAL" -> "Modo manual"
                    "PAUSA" -> "Modo pausa"
                    else -> "Modo sin confirmar"
                },
                color = colorTexto
            )
            listOf("ON" to "Llenar ahora", "OFF" to "Detener bomba", "AUTO" to "Automático")
                .forEach { (cmd, etiqueta) ->
                    OutlinedButton(
                        onClick = { pendiente = cmd },
                        enabled = habilitado && !ocupado,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colorTexto)
                    ) { Text(etiqueta) }
                }
            if (ocupado) Text(if (simulada) "Esperando confirmación de Firebase…" else "Esperando respuesta y telemetría…", color = colorTexto)
            mensaje?.let { Text(it, color = colorTexto) }
            Text(
                if (simulada) velocidadVirtual.orEmpty() else "En la demostración se controla el relé y la bomba física permanece desconectada.",
                color = colorTexto, fontSize = 13.sp
            )
        }
    }

    pendiente?.let { cmd ->
        AlertDialog(
            onDismissRequest = { pendiente = null },
            title = { Text("Confirmar control del relé") },
            text = {
                Text(if (simulada) when (cmd) {
                    "ON" -> "¿Activar el llenado virtual?"
                    "OFF" -> "¿Pausar el relé virtual?"
                    else -> "¿Volver a automático en la simulación?"
                } else when (cmd) {
                    "ON" -> "¿Iniciar el llenado manual de hasta 15 segundos?"
                    "OFF" -> "¿Detener el relé y entrar en pausa durante 30 segundos?"
                    else -> "¿Volver al modo automático?"
                })
            },
            confirmButton = {
                TextButton(enabled = habilitado && !ocupado, onClick = {
                    pendiente = null
                    onComando(cmd)
                }) { Text("Confirmar") }
            },
            dismissButton = { TextButton(onClick = { pendiente = null }) { Text("Cancelar") } }
        )
    }
}
