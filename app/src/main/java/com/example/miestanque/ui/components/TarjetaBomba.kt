package com.example.miestanque.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.miestanque.ui.theme.*

@Composable
fun TarjetaBomba(
    bombaEncendida: Boolean,
    modo: String,
    onModoChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {

    var modoPendiente by remember {
        mutableStateOf<String?>(null)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (bombaEncendida)
                AzulOscuro
            else Blanco
        ),
        border = BorderStroke(
            1.dp,
            if (bombaEncendida) AzulOscuro else BordeClaro
        )
    ) {

        Column(
            modifier = Modifier.padding(14.dp)
        ) {

            if (bombaEncendida) {

                // Estado de llenado
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(Turquesa, CircleShape)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = "Bomba llenando",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Blanco
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    Text(
                        text = "12:04",
                        fontSize = 14.sp,
                        color = TextoClaro
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = if (modo == "Automático")
                        "Se encendió sola al bajar del 20 %. " +
                                "Para en 90 % o a los 45 min, " +
                                "lo que ocurra primero."
                    else
                        "La bomba está funcionando en modo manual.",
                    color = TextoClaro,
                    fontSize = 14.sp,
                    lineHeight = 21.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                LinearProgressIndicator(
                    progress = { 0.27f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp),
                    color = Turquesa,
                    trackColor = FondoConexion
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = {
                        modoPendiente = "Apagar"
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TextoSecundario),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Blanco
                    )
                ) {
                    Text(
                        text = "Detener la bomba",
                        fontSize = 16.sp
                    )
                }

            } else {

                // Estado de bomba apagada
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    Text(
                        text = "Bomba",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextoPrincipal
                    )

                    Text(
                        text = "apagada",
                        fontSize = 14.sp,
                        color = TextoSecundario
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Selector de modo
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            FondoSecundario,
                            RoundedCornerShape(12.dp)
                        )
                        .padding(4.dp)
                ) {

                    listOf(
                        "Automático",
                        "Encender",
                        "Apagar"
                    ).forEach { opcion ->

                        val seleccionado = modo == opcion

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    color = if (seleccionado)
                                        AzulOscuro
                                    else FondoSecundario,
                                    shape = RoundedCornerShape(9.dp)
                                )
                                .clickable {
                                    if (opcion != modo) {
                                        modoPendiente = opcion
                                    }
                                }
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {

                            Text(
                                text = opcion,
                                fontSize = 13.sp,
                                fontWeight = if (seleccionado)
                                    FontWeight.Bold
                                else FontWeight.Normal,
                                color = if (seleccionado)
                                    Blanco
                                else TextoSecundario
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "En automático el dispositivo enciende " +
                            "bajo 20 % y apaga en 90 %.\n" +
                            "El modo manual caduca en 30 min.",
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = TextoSecundario
                )
            }
        }
    }

    // Confirmación del cambio de modo
    if (modoPendiente != null) {

        AlertDialog(
            onDismissRequest = {
                modoPendiente = null
            },
            title = {
                Text("Confirmar cambio")
            },
            text = {
                Text(
                    when (modoPendiente) {
                        "Encender" ->
                            "¿Deseas encender la bomba manualmente?"

                        "Apagar" ->
                            "¿Deseas detener la bomba?"

                        else ->
                            "¿Deseas volver al modo automático?"
                    }
                )
            },
            confirmButton = {

                TextButton(
                    onClick = {
                        modoPendiente?.let {
                            onModoChange(it)
                        }

                        modoPendiente = null
                    }
                ) {
                    Text("Confirmar")
                }
            },
            dismissButton = {

                TextButton(
                    onClick = {
                        modoPendiente = null
                    }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Preview(showBackground = true, widthDp = 393)
@Composable
fun TarjetaBombaApagadaPreview() {
    MiEstanqueTheme {
        TarjetaBomba(
            bombaEncendida = false,
            modo = "Automático",
            onModoChange = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 393)
@Composable
fun TarjetaBombaLlenandoPreview() {
    MiEstanqueTheme {
        TarjetaBomba(
            bombaEncendida = true,
            modo = "Automático",
            onModoChange = {}
        )
    }
}