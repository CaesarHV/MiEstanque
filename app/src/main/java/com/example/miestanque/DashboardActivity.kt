package com.example.miestanque

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import com.example.miestanque.ui.components.TarjetaNivel
import androidx.compose.runtime.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.miestanque.ui.components.TarjetaBomba
import com.example.miestanque.ui.components.TarjetaMedicion
import com.example.miestanque.ui.components.BarraNavegacion
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.clickable

class DashboardActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MiEstanqueTheme {
                DashboardScreen()
            }
        }
    }
}

@Composable
fun DashboardScreen() {
    val contexto = LocalContext.current

    val nivel = 62
    val capacidad = 5000

    // Mediciones simuladas
    val distancia = if (nivel == 18) 165 else 91
    val temperatura = "22,5 °C"

    var modoBomba by remember {
        mutableStateOf("Automático")
    }


    val bombaEncendida = when (modoBomba) {
        "Encender" -> true
        "Apagar" -> false
        else -> nivel < 20
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FondoClaro)
            .safeDrawingPadding()
    ) {

        EncabezadoEstanque()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = 20.dp,
                    vertical = 14.dp
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            TarjetaNivel(
                nivel = nivel,
                capacidad = capacidad
            )

            TarjetaBomba(
                bombaEncendida = bombaEncendida,
                modo = modoBomba,
                onModoChange = {
                    modoBomba = it
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement =
                    Arrangement.spacedBy(12.dp)
            ) {

                TarjetaMedicion(
                    titulo = "Distancia al agua",
                    valor = "$distancia cm",
                    modifier = Modifier.weight(1f)
                )

                TarjetaMedicion(
                    titulo = "Temperatura",
                    valor = temperatura,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Barra inferior fija
        BarraNavegacion(
            seleccion = "Inicio",
            onSeleccion = { opcion ->

                when (opcion) {

                    "Alertas" -> {
                        contexto.startActivity(
                            Intent(
                                contexto,
                                AlertasActivity::class.java
                            )
                        )
                    }

                    "Ajustes" -> {
                        contexto.startActivity(
                            Intent(
                                contexto,
                                ConfiguracionActivity::class.java
                            )
                        )
                    }
                }
            }
        )
    }
}

@Composable
fun EncabezadoEstanque() {
    val contexto = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AzulOscuro)
            .padding(20.dp)
    ) {

        // Nombre del estanque
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {

            Text(
                text = "Estanque casa",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Blanco
            )

            Text(
                text = "⚙",
                fontSize = 28.sp,
                color = TextoClaro,
                modifier = Modifier.clickable {

                    contexto.startActivity(
                        Intent(
                            contexto,
                            ConfiguracionActivity::class.java
                        )
                    )
                }
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "Maquehue · capacidad útil 5.000 L",
            fontSize = 14.sp,
            color = TextoClaro
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Estado de conexión
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    color = FondoConexion,
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(Verde, CircleShape)
            )

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = "Conectado por Wi-Fi",
                fontSize = 13.sp,
                color = TextoClaro
            )

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = "hace 2 min",
                fontSize = 13.sp,
                color = TextoClaro
            )
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun DashboardScreenPreview() {
    MiEstanqueTheme {
        DashboardScreen()
    }
}