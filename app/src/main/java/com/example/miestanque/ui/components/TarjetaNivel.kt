package com.example.miestanque.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.miestanque.numeroLocal
import com.example.miestanque.ui.theme.*

@Composable
fun TarjetaNivel(nivel: Double?, litros: Double?, capacidad: Double?, estado: String?) {
    val nivelBajo = estado == "BAJO"
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Blanco),
        border = BorderStroke(1.dp, BordeClaro)
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 250.dp).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MedidorNivel(nivel = nivel)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("NIVEL ACTUAL", fontSize = 12.sp, letterSpacing = 1.sp, color = TextoSecundario)
                Text(
                    nivel?.let { "${numeroLocal(it, 1)} %" } ?: "—",
                    fontSize = 36.sp, fontWeight = FontWeight.Bold,
                    color = if (nivelBajo) Naranja else TextoPrincipal
                )
                Text(litros?.let { "${numeroLocal(it, 2)} L" } ?: "— L", color = TurquesaOscuro)
                Text(capacidad?.let { "Capacidad ${numeroLocal(it, 2)} L" } ?: "Capacidad —")
                Text(
                    when (estado) {
                        "BAJO" -> "Nivel bajo"
                        "MEDIO" -> "Nivel medio"
                        "NORMAL" -> "Nivel normal"
                        "INICIO" -> "Sensor iniciando"
                        "ERROR" -> "Sensor inválido"
                        else -> "Nivel sin lectura"
                    },
                    color = if (nivelBajo) Naranja else TextoPrincipal,
                    modifier = Modifier
                        .background(if (nivelBajo) NaranjaClaro else FondoSecundario, RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
