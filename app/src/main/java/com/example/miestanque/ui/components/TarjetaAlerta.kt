package com.example.miestanque.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.miestanque.model.Alerta
import com.example.miestanque.ui.theme.*

@Composable
fun TarjetaAlerta(
    alerta: Alerta,
    onClick: () -> Unit = {}
) {

    val colorAlerta = when (alerta.gravedad) {
        "Critica" -> Naranja
        "Correcta" -> Verde
        else -> Ambar
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = Blanco
        ),
        border = BorderStroke(1.dp, BordeClaro)
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {

            // Borde lateral de gravedad
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(colorAlerta)
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalAlignment = Alignment.Top
            ) {

                IconoAlerta(
                    alerta = alerta,
                    color = colorAlerta
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f)
                ) {

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {

                        Text(
                            text = alerta.titulo,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextoPrincipal,
                            modifier = Modifier.weight(1f)
                        )

                        Spacer(
                            modifier = Modifier.width(8.dp)
                        )

                        Text(
                            text = alerta.hora,
                            fontSize = 12.sp,
                            color = TextoSecundario
                        )
                    }

                    Spacer(
                        modifier = Modifier.height(5.dp)
                    )

                    Text(
                        text = alerta.descripcion,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = TextoSecundario
                    )
                }
            }
        }
    }
}

@Composable
fun IconoAlerta(
    alerta: Alerta,
    color: Color
) {

    Canvas(
        modifier = Modifier.size(22.dp)
    ) {

        val w = size.width
        val h = size.height
        val grosor = 1.8.dp.toPx()

        when {

            alerta.gravedad == "Correcta" -> {

                val check = Path().apply {
                    moveTo(w * 0.15f, h * 0.50f)
                    lineTo(w * 0.40f, h * 0.75f)
                    lineTo(w * 0.85f, h * 0.25f)
                }

                drawPath(
                    path = check,
                    color = color,
                    style = Stroke(
                        width = grosor,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            alerta.tipo == "Nivel" -> {

                val gota = Path().apply {

                    moveTo(w * 0.50f, h * 0.08f)

                    cubicTo(
                        w * 0.35f, h * 0.30f,
                        w * 0.15f, h * 0.50f,
                        w * 0.20f, h * 0.68f
                    )

                    cubicTo(
                        w * 0.25f, h * 1.0f,
                        w * 0.75f, h * 1.0f,
                        w * 0.80f, h * 0.68f
                    )

                    cubicTo(
                        w * 0.85f, h * 0.50f,
                        w * 0.65f, h * 0.30f,
                        w * 0.50f, h * 0.08f
                    )

                    close()
                }

                drawPath(
                    path = gota,
                    color = color,
                    style = Stroke(width = grosor)
                )

                drawLine(
                    color = color,
                    start = Offset(w * 0.50f, h * 0.38f),
                    end = Offset(w * 0.50f, h * 0.68f),
                    strokeWidth = grosor,
                    cap = StrokeCap.Round
                )
            }

            alerta.tipo == "Bomba" -> {

                val centro = Offset(w / 2, h / 2)

                drawCircle(
                    color = color,
                    radius = w * 0.40f,
                    style = Stroke(width = grosor)
                )

                drawLine(
                    color = color,
                    start = centro,
                    end = Offset(w * 0.50f, h * 0.25f),
                    strokeWidth = grosor,
                    cap = StrokeCap.Round
                )

                drawLine(
                    color = color,
                    start = centro,
                    end = Offset(w * 0.70f, h * 0.60f),
                    strokeWidth = grosor,
                    cap = StrokeCap.Round
                )
            }

            else -> {

                val triangulo = Path().apply {
                    moveTo(w * 0.50f, h * 0.10f)
                    lineTo(w * 0.95f, h * 0.90f)
                    lineTo(w * 0.05f, h * 0.90f)
                    close()
                }

                drawPath(
                    path = triangulo,
                    color = color,
                    style = Stroke(
                        width = grosor,
                        join = StrokeJoin.Round
                    )
                )

                drawLine(
                    color = color,
                    start = Offset(w * 0.50f, h * 0.38f),
                    end = Offset(w * 0.50f, h * 0.60f),
                    strokeWidth = grosor,
                    cap = StrokeCap.Round
                )

                drawCircle(
                    color = color,
                    radius = grosor / 2,
                    center = Offset(w * 0.50f, h * 0.75f)
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 393)
@Composable
fun TarjetaAlertaPreview() {

    MiEstanqueTheme {

        Column(
            modifier = Modifier
                .background(FondoClaro)
                .padding(20.dp)
        ) {

            TarjetaAlerta(
                alerta = Alerta(
                    id = 1,
                    tipo = "Nivel",
                    titulo = "Nivel bajo",
                    descripcion = "Bajó a 18 %. La bomba se encendió sola.",
                    dia = "HOY",
                    hora = "09:14",
                    gravedad = "Critica"
                )
            )
        }
    }
}