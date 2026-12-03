package com.example.miestanque

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.miestanque.ui.theme.*

class VinculacionActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MiEstanqueTheme {

                VinculacionScreen(

                    onVincular = {

                        getSharedPreferences(
                            "miestanque_demo",
                            MODE_PRIVATE
                        ).edit()
                            .putBoolean("vinculado", true)
                            .apply()

                        abrirDashboard()
                    },

                    onOmitir = {
                        abrirDashboard()
                    },

                    onVolver = {
                        finish()
                    }
                )
            }
        }
    }

    private fun abrirDashboard() {

        val intent = Intent(
            this,
            DashboardActivity::class.java
        )

        intent.addFlags(
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
        )

        startActivity(intent)
        finish()
    }
}

@Composable
fun VinculacionScreen(
    onVincular: () -> Unit = {},
    onOmitir: () -> Unit = {},
    onVolver: () -> Unit = {}
) {

    var paso by remember { mutableStateOf(1) }

    val volverPaso: () -> Unit = {
        if (paso > 1) paso-- else onVolver()
    }
    BackHandler(onBack = volverPaso)

    var red by remember {
        mutableStateOf("WiFi-Casa")
    }

    var clave by remember {
        mutableStateOf("")
    }

    var mostrarClave by remember {
        mutableStateOf(false)
    }

    var menuRedes by remember {
        mutableStateOf(false)
    }

    var sensorEncontrado by remember {
        mutableStateOf(false)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FondoClaro)
            .safeDrawingPadding()
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Blanco)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            TextButton(
                onClick = volverPaso
            ) {
                Text("‹", fontSize = 30.sp)
            }

            Text(
                text = "Vincular sensor",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = TextoPrincipal,
                modifier = Modifier.weight(1f)
            )

            Text(
                text = "$paso / 3",
                color = TextoSecundario,
                fontSize = 14.sp
            )
        }

        HorizontalDivider(color = BordeClaro)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            when (paso) {

                1 -> {

                    Text(
                        text = "Dos permisos, y para qué sirve cada uno",
                        fontSize = 26.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "Android te los pedirá en pantallas aparte. Puedes rechazarlos: te explicamos qué se pierde.",
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = TextoSecundario
                    )

                    TarjetaPermiso(
                        icono = "⌁",
                        titulo = "Dispositivos cercanos",
                        descripcion = "Para encontrar el sensor y entregarle la clave de tu red Wi-Fi.",
                        informacion = "La app no deduce tu ubicación a partir de las redes que ve.",
                        advertencia = "Sin él: no se puede emparejar."
                    )

                    TarjetaPermiso(
                        icono = "♧",
                        titulo = "Notificaciones",
                        descripcion = "Para avisarte si el nivel baja del 20 %, hay riesgo de rebalse o el sensor deja de responder.",
                        informacion = "",
                        advertencia = "Sin él: la app funciona, pero solo te enteras al abrirla."
                    )

                    Text(
                        text = "Los permisos reales dependerán de la versión de Android y del método de vinculación.",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = TextoSecundario
                    )
                }

                2 -> {

                    Text(
                        text = "Encuentra tu sensor",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "Comprueba que el dispositivo esté encendido y cerca de tu teléfono.",
                        color = TextoSecundario,
                        fontSize = 15.sp
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {

                        Image(
                            painter = painterResource(
                                R.drawable.logo_miestanque
                            ),
                            contentDescription = "Sensor MiEstanque",
                            modifier = Modifier.size(100.dp)
                        )
                    }

                    if (sensorEncontrado) {

                        TarjetaSensorEncontrado()

                    } else {

                        Text(
                            text = "Pulsa Buscar sensor para simular la detección.",
                            color = TextoSecundario
                        )
                    }
                }

                3 -> {

                    TarjetaSensorEncontrado()

                    Text(
                        text = "Dale acceso a tu red",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "El sensor necesita tu Wi-Fi para enviar las mediciones dentro de la red local.",
                        fontSize = 15.sp,
                        color = TextoSecundario
                    )

                    Text("Red Wi-Fi")

                    Box {

                        OutlinedButton(
                            onClick = {
                                menuRedes = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {

                            Text(
                                text = red,
                                modifier = Modifier.weight(1f)
                            )

                            Text("⌄")
                        }

                        DropdownMenu(
                            expanded = menuRedes,
                            onDismissRequest = {
                                menuRedes = false
                            }
                        ) {

                            listOf(
                                "WiFi-Casa",
                                "MiEstanque-Red",
                                "Red de prueba"
                            ).forEach { opcion ->

                                DropdownMenuItem(
                                    text = {
                                        Text(opcion)
                                    },
                                    onClick = {
                                        red = opcion
                                        menuRedes = false
                                    }
                                )
                            }
                        }
                    }

                    Text("Contraseña de la red")

                    OutlinedTextField(
                        value = clave,
                        onValueChange = {
                            clave = it
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = {
                            Text("Contraseña de prueba")
                        },
                        visualTransformation =
                            if (mostrarClave)
                                VisualTransformation.None
                            else
                                PasswordVisualTransformation(),
                        trailingIcon = {

                            TextButton(
                                onClick = {
                                    mostrarClave = !mostrarClave
                                }
                            ) {

                                Text(
                                    if (mostrarClave)
                                        "Ocultar"
                                    else "Ver"
                                )
                            }
                        },
                        shape = RoundedCornerShape(10.dp)
                    )

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = TurquesaClaro
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {

                        Text(
                            text = "Modo demostración: utiliza una contraseña de prueba. No se enviará ni almacenará ninguna credencial real.",
                            color = TurquesaOscuro,
                            modifier = Modifier.padding(16.dp),
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Button(
                onClick = {

                    when (paso) {

                        1 -> paso = 2

                        2 -> {
                            if (sensorEncontrado) {
                                paso = 3
                            } else {
                                sensorEncontrado = true
                            }
                        }

                        3 -> onVincular()
                    }
                },
                enabled = paso != 3 || clave.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AzulOscuro
                )
            ) {

                Text(
                    text = when (paso) {

                        1 -> "Entiendo, continuar"

                        2 -> if (sensorEncontrado)
                            "Seleccionar sensor"
                        else "Buscar sensor"

                        else -> "Vincular"
                    },
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (paso == 1) {

                TextButton(onClick = onOmitir) {
                    Text(
                        text = "Vincular más tarde",
                        color = TurquesaOscuro
                    )
                }
            }
        }
    }
}

@Composable
fun TarjetaPermiso(
    icono: String,
    titulo: String,
    descripcion: String,
    informacion: String,
    advertencia: String
) {

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = Blanco
        ),
        border = BorderStroke(1.dp, BordeClaro)
    ) {

        Row(
            modifier = Modifier.padding(16.dp)
        ) {

            Text(
                text = icono,
                fontSize = 30.sp,
                color = Turquesa
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                Text(
                    text = titulo,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = descripcion,
                    color = TextoSecundario,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )

                if (informacion.isNotEmpty()) {

                    Text(
                        text = informacion,
                        color = TurquesaOscuro,
                        fontSize = 13.sp
                    )
                }

                Text(
                    text = advertencia,
                    color = TextoSecundario,
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
fun TarjetaSensorEncontrado() {

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = Blanco
        ),
        border = BorderStroke(1.dp, BordeClaro)
    ) {

        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Image(
                painter = painterResource(
                    R.drawable.logo_miestanque
                ),
                contentDescription = "Sensor",
                modifier = Modifier.size(48.dp)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column {

                Text(
                    text = "SENSOR ENCONTRADO",
                    color = Verde,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )

                Text(
                    text = "MiEstanque-A4C1",
                    fontSize = 19.sp,
                    color = TextoPrincipal
                )

                Text(
                    text = "Dispositivo simulado · señal fuerte",
                    color = TextoSecundario,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun VinculacionScreenPreview() {

    MiEstanqueTheme {
        VinculacionScreen()
    }
}