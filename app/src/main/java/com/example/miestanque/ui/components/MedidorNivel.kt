package com.example.miestanque.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview
import com.example.miestanque.ui.theme.*

@Composable
fun MedidorNivel(
    nivel: Double?,
    umbralBajo: Int = 20,
    umbralAlto: Int = 90
) {

    val porcentaje = nivel?.toFloat()
    val nivelBajo = porcentaje != null && porcentaje <= umbralBajo

    Row(
        modifier = Modifier.height(220.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {

        // Escala numérica
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(34.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            listOf(100, 75, 50, 25, 0).forEach { valor ->
                Text(
                    text = valor.toString(),
                    fontSize = 12.sp,
                    color = TextoSecundario
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Medidor gráfico
        Canvas(
            modifier = Modifier
                .width(66.dp)
                .fillMaxHeight()
                .padding(vertical = 9.dp)
        ) {

            val alto = size.height
            val ancho = 40.dp.toPx()
            val inicioX = 15.dp.toPx()
            val radio = ancho / 2

            val alturaAgua = alto * (porcentaje ?: 0f) / 100f

            // Fondo del medidor
            drawRoundRect(
                color = FondoSecundario,
                topLeft = Offset(inicioX, 0f),
                size = Size(ancho, alto),
                cornerRadius = CornerRadius(radio)
            )

            val contorno = Path().apply {
                addRoundRect(
                    RoundRect(
                        rect = Rect(
                            left = inicioX,
                            top = 0f,
                            right = inicioX + ancho,
                            bottom = alto
                        ),
                        cornerRadius = CornerRadius(radio)
                    )
                )
            }

            clipPath(contorno) {

                // Zona de llenado
                if (nivelBajo) {
                    val posicionMeta =
                        alto * (1 - umbralAlto / 100f)

                    drawRect(
                        color = TurquesaClaro,
                        topLeft = Offset(
                            inicioX,
                            posicionMeta
                        ),
                        size = Size(
                            ancho,
                            alto - posicionMeta
                        )
                    )
                }

                // Nivel actual del agua
                drawRect(
                    color = if (nivelBajo) Naranja else Turquesa,
                    topLeft = Offset(
                        inicioX,
                        alto - alturaAgua
                    ),
                    size = Size(ancho, alturaAgua)
                )
            }

            // Borde del medidor
            drawRoundRect(
                color = BordeClaro,
                topLeft = Offset(inicioX, 0f),
                size = Size(ancho, alto),
                cornerRadius = CornerRadius(radio),
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Marcas de la escala
            for (i in 0..8) {

                val posicionY = alto * i / 8f

                drawLine(
                    color = TextoSecundario.copy(alpha = 0.5f),
                    start = Offset(
                        if (i % 2 == 0) 0f else 5.dp.toPx(),
                        posicionY
                    ),
                    end = Offset(
                        10.dp.toPx(),
                        posicionY
                    ),
                    strokeWidth = 1.5.dp.toPx()
                )
            }

            // Umbral de encendido
            val posicionBaja =
                alto * (1 - umbralBajo / 100f)

            drawLine(
                color = Naranja,
                start = Offset(inicioX - 2.dp.toPx(), posicionBaja),
                end = Offset(inicioX + ancho + 2.dp.toPx(), posicionBaja),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(4.dp.toPx(), 4.dp.toPx())
                )
            )

            // Umbral de apagado
            val posicionAlta =
                alto * (1 - umbralAlto / 100f)

            drawLine(
                color = Ambar,
                start = Offset(inicioX - 2.dp.toPx(), posicionAlta),
                end = Offset(inicioX + ancho + 2.dp.toPx(), posicionAlta),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(4.dp.toPx(), 4.dp.toPx())
                )
            )
        }

        // Etiquetas de los umbrales
        Box(
            modifier = Modifier
                .width(25.dp)
                .fillMaxHeight()
        ) {

            Text(
                text = umbralAlto.toString(),
                color = Ambar,
                fontSize = 11.sp,
                modifier = Modifier.offset(
                    y = (202f * (1 - umbralAlto / 100f)).dp
                )
            )

            Text(
                text = umbralBajo.toString(),
                color = Naranja,
                fontSize = 11.sp,
                modifier = Modifier.offset(
                    y = (202f * (1 - umbralBajo / 100f)).dp
                )
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun MedidorNivelPreview() {
    MiEstanqueTheme {
        MedidorNivel(nivel = 62.0)
    }
}