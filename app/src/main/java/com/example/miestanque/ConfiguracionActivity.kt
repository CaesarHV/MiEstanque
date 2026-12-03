package com.example.miestanque

import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.miestanque.ui.components.BarraNavegacion
import com.example.miestanque.ui.theme.*
import android.content.Intent

class ConfiguracionActivity : ActivityPrivada() {

    override fun mostrarPantalla() {
        enableEdgeToEdge()

        setContent {
            MiEstanqueTheme {
                ConfiguracionScreen(
                    correoCuenta = authRepository.currentUser?.email,
                    onCerrarSesion = {
                        if (sesionVigente()) {
                            authRepository.cerrarSesion()
                            abrirDestinoSesion(null)
                        }
                    },

                    onVolver = {
                        finish()
                    },

                    onCambiarRed = {

                        startActivity(
                            Intent(
                                this@ConfiguracionActivity,
                                VinculacionActivity::class.java
                            ).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        )
                    }
                )
            }
        }
    }
}

@Composable
fun ConfiguracionScreen(
    onVolver: () -> Unit = {},
    onCambiarRed: () -> Unit = {},
    correoCuenta: String? = null,
    onCerrarSesion: () -> Unit = {}
) {

    var capacidad by remember { mutableStateOf("5000") }
    var distanciaFondo by remember { mutableStateOf("195") }
    var distanciaMaxima by remember { mutableStateOf("28") }
    var umbralBajo by remember { mutableStateOf("20") }
    var umbralAlto by remember { mutableStateOf("90") }
    var tiempoMaximo by remember { mutableStateOf("45") }

    var mostrarConfirmacion by remember {
        mutableStateOf(false)
    }

    var mostrarSeguridad by remember {
        mutableStateOf(false)
    }

    var mostrarCerrarSesion by remember { mutableStateOf(false) }

    val cap = capacidad.toIntOrNull() ?: 0
    val fondo = distanciaFondo.toIntOrNull() ?: 0
    val maximo = distanciaMaxima.toIntOrNull() ?: 0
    val bajo = umbralBajo.toIntOrNull() ?: -1
    val alto = umbralAlto.toIntOrNull() ?: -1
    val tiempo = tiempoMaximo.toIntOrNull() ?: 0

    val datosValidos =
        cap > 0 &&
                fondo > 0 &&
                maximo > 0 &&
                maximo < fondo &&
                bajo in 0..99 &&
                alto in 1..100 &&
                bajo < alto &&
                tiempo > 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FondoClaro)
            .safeDrawingPadding()
    ) {

        // Encabezado
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Blanco)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            TextButton(onClick = onVolver) {
                Text("‹", fontSize = 32.sp)
            }

            Text(
                text = "Configuración",
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                color = TextoPrincipal
            )
        }

        HorizontalDivider(color = BordeClaro)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {

            TituloConfiguracion("MEDIDAS DEL ESTANQUE")

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = Blanco
                ),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, BordeClaro)
            ) {

                Column(
                    modifier = Modifier.padding(16.dp)
                ) {

                    DiagramaEstanque(
                        distanciaFondo = distanciaFondo,
                        distanciaMaxima = distanciaMaxima
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Mide ambas distancias desde la cara del sensor. Con esto el Arduino convierte la lectura en porcentaje y litros.",
                        color = TextoSecundario,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            }

            TarjetaConfiguracion {

                CampoConfiguracion(
                    titulo = "Capacidad útil",
                    valor = capacidad,
                    unidad = "L",
                    error = cap <= 0,
                    onValueChange = { capacidad = it }
                )

                HorizontalDivider(color = BordeClaro)

                CampoConfiguracion(
                    titulo = "Distancia al fondo",
                    valor = distanciaFondo,
                    unidad = "cm",
                    error = fondo <= 0,
                    onValueChange = { distanciaFondo = it }
                )

                HorizontalDivider(color = BordeClaro)

                CampoConfiguracion(
                    titulo = "Distancia al nivel máximo",
                    valor = distanciaMaxima,
                    unidad = "cm",
                    error = maximo <= 0 || maximo >= fondo,
                    onValueChange = { distanciaMaxima = it }
                )
            }

            TituloConfiguracion("UMBRALES DE LA BOMBA")

            TarjetaConfiguracion {

                CampoConfiguracion(
                    titulo = "Enciende bajo",
                    valor = umbralBajo,
                    unidad = "%",
                    error = bajo !in 0..99 || bajo >= alto,
                    onValueChange = { umbralBajo = it }
                )

                HorizontalDivider(color = BordeClaro)

                CampoConfiguracion(
                    titulo = "Apaga en",
                    valor = umbralAlto,
                    unidad = "%",
                    error = alto !in 1..100 || alto <= bajo,
                    onValueChange = { umbralAlto = it }
                )

                HorizontalDivider(color = BordeClaro)

                CampoConfiguracion(
                    titulo = "Tiempo máximo",
                    valor = tiempoMaximo,
                    unidad = "min",
                    error = tiempo <= 0,
                    onValueChange = { tiempoMaximo = it }
                )
            }

            TituloConfiguracion("SEGURIDAD")

            TarjetaConfiguracion {

                TextButton(
                    onClick = {
                        mostrarSeguridad = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Clave que firma los comandos   ••••••",
                        color = TextoPrincipal
                    )
                }

                HorizontalDivider(color = BordeClaro)

                TextButton(
                    onClick = onCambiarRed,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Cambiar red Wi-Fi del sensor  ›",
                        color = TextoPrincipal
                    )
                }
            }

            if (correoCuenta != null) {
                TituloConfiguracion("CUENTA")

                TarjetaConfiguracion {
                    Text(
                        text = correoCuenta,
                        color = TextoPrincipal,
                        modifier = Modifier.padding(16.dp)
                    )
                    HorizontalDivider(color = BordeClaro)
                    TextButton(
                        onClick = { mostrarCerrarSesion = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cerrar sesión")
                    }
                }
            }

            if (!datosValidos) {
                Text(
                    text = "Revisa los valores ingresados antes de guardar.",
                    color = Naranja,
                    fontSize = 13.sp
                )
            }
        }

        Button(
            onClick = {
                mostrarConfirmacion = true
            },
            enabled = datosValidos,
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .height(54.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AzulOscuro
            )
        ) {
            Text(
                text = "Guardar cambios",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }

        BarraNavegacion(seleccion = "Ajustes")
    }

    if (mostrarConfirmacion) {

        AlertDialog(
            onDismissRequest = {
                mostrarConfirmacion = false
            },
            title = {
                Text("Configuración válida")
            },
            text = {
                Text(
                    "Los parámetros son válidos. El envío al Arduino todavía está simulado."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        mostrarConfirmacion = false
                    }
                ) {
                    Text("Aceptar")
                }
            }
        )
    }

    if (mostrarCerrarSesion) {
        AlertDialog(
            onDismissRequest = { mostrarCerrarSesion = false },
            title = { Text("Cerrar sesión") },
            text = { Text("¿Quieres cerrar tu sesión de MiEstanque?") },
            confirmButton = {
                TextButton(onClick = {
                    mostrarCerrarSesion = false
                    onCerrarSesion()
                }) {
                    Text("Cerrar sesión")
                }
            },
            dismissButton = {
                TextButton(onClick = { mostrarCerrarSesion = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (mostrarSeguridad) {

        AlertDialog(
            onDismissRequest = {
                mostrarSeguridad = false
            },
            title = {
                Text("Seguridad")
            },
            text = {
                Text(
                    "La firma de comandos se habilitará al integrar el dispositivo."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        mostrarSeguridad = false
                    }
                ) {
                    Text("Aceptar")
                }
            }
        )
    }
}

@Composable
fun TituloConfiguracion(titulo: String) {

    Text(
        text = titulo,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = TextoSecundario
    )
}

@Composable
fun TarjetaConfiguracion(
    contenido: @Composable ColumnScope.() -> Unit
) {

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = Blanco
        ),
        border = BorderStroke(1.dp, BordeClaro)
    ) {
        Column(content = contenido)
    }
}

@Composable
fun CampoConfiguracion(
    titulo: String,
    valor: String,
    unidad: String,
    error: Boolean,
    onValueChange: (String) -> Unit
) {

    Column(
        modifier = Modifier.padding(12.dp)
    ) {

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Text(
                text = titulo,
                color = TextoPrincipal,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f)
            )

            OutlinedTextField(
                value = valor,
                onValueChange = {
                    if (it.all { caracter ->
                            caracter.isDigit()
                        }) {
                        onValueChange(it)
                    }
                },
                modifier = Modifier.width(110.dp),
                singleLine = true,
                isError = error,
                suffix = {
                    Text(unidad)
                },
                shape = RoundedCornerShape(10.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = FondoClaro,
                    unfocusedContainerColor = FondoClaro
                )
            )
        }

        if (error) {
            Text(
                text = "Valor fuera del rango permitido.",
                color = Naranja,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
fun DiagramaEstanque(
    distanciaFondo: String,
    distanciaMaxima: String
) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                "$distanciaFondo cm",
                color = TextoPrincipal,
                fontSize = 14.sp
            )
            Text(
                "al fondo",
                color = TextoSecundario,
                fontSize = 12.sp
            )
        }

        Canvas(
            modifier = Modifier
                .weight(2f)
                .height(155.dp)
        ) {

            val w = size.width
            val h = size.height
            val borde = 2.dp.toPx()

            drawRoundRect(
                color = TurquesaClaro,
                topLeft = Offset(w * 0.12f, h * 0.58f),
                size = Size(w * 0.76f, h * 0.35f),
                cornerRadius = CornerRadius(8.dp.toPx())
            )

            drawRoundRect(
                color = AzulOscuro,
                topLeft = Offset(w * 0.12f, h * 0.20f),
                size = Size(w * 0.76f, h * 0.73f),
                cornerRadius = CornerRadius(8.dp.toPx()),
                style = Stroke(borde)
            )

            drawRoundRect(
                color = AzulOscuro,
                topLeft = Offset(w * 0.34f, h * 0.03f),
                size = Size(w * 0.32f, h * 0.10f),
                cornerRadius = CornerRadius(3.dp.toPx()),
                style = Stroke(borde)
            )

            drawLine(
                color = AzulOscuro,
                start = Offset(w * 0.50f, h * 0.13f),
                end = Offset(w * 0.50f, h * 0.20f),
                strokeWidth = borde
            )

            drawLine(
                color = Turquesa,
                start = Offset(w * 0.12f, h * 0.36f),
                end = Offset(w * 0.88f, h * 0.36f),
                strokeWidth = borde,
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(8f, 8f)
                )
            )

            drawLine(
                color = TextoSecundario,
                start = Offset(w * 0.03f, h * 0.20f),
                end = Offset(w * 0.03f, h * 0.93f),
                strokeWidth = borde
            )
        }

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                "$distanciaMaxima cm",
                color = TurquesaOscuro,
                fontSize = 14.sp
            )
            Text(
                "nivel máx.",
                color = TextoSecundario,
                fontSize = 12.sp
            )
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun ConfiguracionScreenPreview() {

    MiEstanqueTheme {
        ConfiguracionScreen()
    }
}