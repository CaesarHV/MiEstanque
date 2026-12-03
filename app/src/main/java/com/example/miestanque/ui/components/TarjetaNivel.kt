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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.miestanque.ui.theme.*
import java.text.NumberFormat
import java.util.Locale

@Composable
fun TarjetaNivel(
    nivel: Int,
    capacidad: Int,
    modifier: Modifier = Modifier
) {

    val porcentaje = nivel.coerceIn(0, 100)
    val litros = (capacidad * porcentaje / 100f).toInt()

    val formato = NumberFormat.getIntegerInstance(
        Locale.forLanguageTag("es-CL")
    )

    val nivelBajo = porcentaje < 20

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Blanco
        ),
        border = BorderStroke(1.dp, BordeClaro)
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 250.dp)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {

            MedidorNivel(nivel = porcentaje)

            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    text = "NIVEL ACTUAL",
                    fontSize = 12.sp,
                    letterSpacing = 1.sp,
                    color = TextoSecundario
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.Bottom
                ) {

                    Text(
                        text = porcentaje.toString(),
                        fontSize = 56.sp,
                        lineHeight = 60.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (nivelBajo) Naranja
                        else TextoPrincipal
                    )

                    Text(
                        text = "%",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (nivelBajo) Naranja
                        else TextoPrincipal,
                        modifier = Modifier.padding(
                            bottom = 6.dp
                        )
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "${formato.format(litros)} L",
                    fontSize = 21.sp,
                    color = TurquesaOscuro
                )

                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .background(
                            color = if (nivelBajo)
                                NaranjaClaro
                            else VerdeClaro,
                            shape = RoundedCornerShape(50)
                        )
                        .padding(
                            horizontal = 12.dp,
                            vertical = 7.dp
                        )
                ) {

                    Text(
                        text = if (nivelBajo)
                            "Nivel bajo"
                        else "Nivel normal",
                        color = if (nivelBajo)
                            Naranja
                        else Verde,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (nivelBajo) {

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "La zona clara marca hasta dónde va a llenar.",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = TextoSecundario
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 393)
@Composable
fun TarjetaNivelPreview() {
    MiEstanqueTheme {
        TarjetaNivel(
            nivel = 62,
            capacidad = 5000
        )
    }
}