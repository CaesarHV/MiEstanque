package com.example.miestanque.ui.components

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.example.miestanque.AlertasActivity
import com.example.miestanque.ConfiguracionActivity
import com.example.miestanque.DashboardActivity
import com.example.miestanque.ui.theme.*
import kotlin.math.cos
import kotlin.math.sin

internal fun navegarSeccion(activity: Activity, opcion: String) {
    val destino = when (opcion) {
        "Inicio" -> DashboardActivity::class.java
        "Alertas" -> AlertasActivity::class.java
        "Ajustes" -> ConfiguracionActivity::class.java
        else -> return
    }

    if (activity.javaClass == destino) return

    val intent = Intent(activity, destino).addFlags(
        Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
    )
    activity.startActivity(intent)

    // Dashboard es la base. Al cambiar de seccion, se cierra la anterior.
    if (activity !is DashboardActivity) {
        activity.finish()
    }
}

@Composable
fun BarraNavegacion(seleccion: String) {
    val activity = LocalActivity.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Blanco)
    ) {

        HorizontalDivider(
            color = BordeClaro,
            thickness = 1.dp
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {

            listOf(
                "Inicio",
                "Alertas",
                "Ajustes"
            ).forEach { opcion ->

                val activo = seleccion == opcion

                val color = if (activo)
                    AzulOscuro
                else TextoSecundario

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            activity?.let { navegarSeccion(it, opcion) }
                        }
                        .padding(vertical = 4.dp),
                    horizontalAlignment =
                        Alignment.CenterHorizontally
                ) {

                    IconoNavegacion(
                        nombre = opcion,
                        color = color
                    )

                    Spacer(
                        modifier = Modifier.height(5.dp)
                    )

                    Text(
                        text = opcion,
                        fontSize = 13.sp,
                        color = color,
                        fontWeight = if (activo)
                            FontWeight.Bold
                        else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@Composable
fun IconoNavegacion(
    nombre: String,
    color: Color
) {

    Canvas(
        modifier = Modifier.size(26.dp)
    ) {

        val w = size.width
        val h = size.height
        val grosor = 1.8.dp.toPx()

        when (nombre) {

            "Inicio" -> {

                val casa = Path().apply {
                    moveTo(w * 0.10f, h * 0.45f)
                    lineTo(w * 0.50f, h * 0.10f)
                    lineTo(w * 0.90f, h * 0.45f)

                    moveTo(w * 0.22f, h * 0.36f)
                    lineTo(w * 0.22f, h * 0.90f)
                    lineTo(w * 0.78f, h * 0.90f)
                    lineTo(w * 0.78f, h * 0.36f)
                }

                drawPath(
                    path = casa,
                    color = color,
                    style = Stroke(
                        width = grosor,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            "Alertas" -> {

                val campana = Path().apply {
                    moveTo(w * 0.15f, h * 0.75f)

                    quadraticTo(
                        w * 0.27f, h * 0.62f,
                        w * 0.27f, h * 0.40f
                    )

                    cubicTo(
                        w * 0.27f, h * 0.05f,
                        w * 0.73f, h * 0.05f,
                        w * 0.73f, h * 0.40f
                    )

                    quadraticTo(
                        w * 0.73f, h * 0.62f,
                        w * 0.85f, h * 0.75f
                    )

                    close()
                }

                drawPath(
                    path = campana,
                    color = color,
                    style = Stroke(
                        width = grosor,
                        join = StrokeJoin.Round
                    )
                )

                drawArc(
                    color = color,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(
                        w * 0.40f,
                        h * 0.80f
                    ),
                    size = Size(
                        w * 0.20f,
                        h * 0.12f
                    ),
                    style = Stroke(width = grosor)
                )
            }

            "Ajustes" -> {

                val centro = Offset(w / 2, h / 2)

                drawCircle(
                    color = color,
                    radius = w * 0.18f,
                    center = centro,
                    style = Stroke(width = grosor)
                )

                for (i in 0..7) {

                    val angulo = Math.toRadians(
                        i * 45.0
                    )

                    drawLine(
                        color = color,
                        start = Offset(
                            centro.x +
                                    cos(angulo).toFloat() * w * 0.30f,
                            centro.y +
                                    sin(angulo).toFloat() * h * 0.30f
                        ),
                        end = Offset(
                            centro.x +
                                    cos(angulo).toFloat() * w * 0.43f,
                            centro.y +
                                    sin(angulo).toFloat() * h * 0.43f
                        ),
                        strokeWidth = grosor,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 393)
@Composable
fun BarraNavegacionPreview() {

    MiEstanqueTheme {

        BarraNavegacion(seleccion = "Inicio")
    }
}