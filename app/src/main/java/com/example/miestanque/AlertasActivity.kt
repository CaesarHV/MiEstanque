package com.example.miestanque

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.miestanque.model.Alerta
import com.example.miestanque.ui.components.BarraNavegacion
import com.example.miestanque.ui.components.TarjetaAlerta
import com.example.miestanque.ui.theme.*
import android.content.Intent
import android.app.Activity
import androidx.compose.ui.platform.LocalContext

class AlertasActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MiEstanqueTheme {
                AlertasScreen()
            }
        }
    }
}

@Composable
fun AlertasScreen() {
    val contexto = LocalContext.current

    var filtro by remember {
        mutableStateOf("Todas")
    }

    var alertaSeleccionada by remember {
        mutableStateOf<Alerta?>(null)
    }

    val alertas = remember {
        obtenerAlertasSimuladas()
    }

    val alertasFiltradas = if (filtro == "Todas") {
        alertas
    } else {
        alertas.filter {
            it.tipo == filtro
        }
    }

    val alertasAgrupadas = alertasFiltradas.groupBy {
        it.dia
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FondoClaro)
            .safeDrawingPadding()
    ) {

        EncabezadoAlertas(
            filtro = filtro,
            onFiltroChange = {
                filtro = it
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            alertasAgrupadas.forEach { (dia, eventos) ->

                item {

                    Text(
                        text = dia,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = TextoSecundario,
                        modifier = Modifier.padding(
                            top = 4.dp,
                            bottom = 2.dp
                        )
                    )
                }

                items(
                    items = eventos,
                    key = { it.id }
                ) { alerta ->

                    TarjetaAlerta(
                        alerta = alerta,
                        onClick = {
                            alertaSeleccionada = alerta
                        }
                    )
                }
            }

            if (alertasFiltradas.isEmpty()) {

                item {

                    Text(
                        text = "No hay alertas de este tipo.",
                        color = TextoSecundario,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            item {

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {

                    Text(
                        text = "Historial de los últimos 30 días",
                        color = TextoSecundario,
                        fontSize = 13.sp
                    )
                }
            }
        }

        BarraNavegacion(
            seleccion = "Alertas",
            onSeleccion = { opcion ->

                when (opcion) {

                    "Inicio" -> {
                        (contexto as? Activity)?.finish()
                    }

                    "Ajustes" -> {

                        contexto.startActivity(
                            Intent(
                                contexto,
                                ConfiguracionActivity::class.java
                            )
                        )

                        (contexto as? Activity)?.finish()
                    }
                }
            }
        )
    }

    // Detalle del evento seleccionado
    alertaSeleccionada?.let { alerta ->

        AlertDialog(
            onDismissRequest = {
                alertaSeleccionada = null
            },
            title = {
                Text(alerta.titulo)
            },
            text = {

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    Text("Tipo: ${alerta.tipo}")
                    Text("Fecha: ${alerta.dia}")
                    Text("Hora: ${alerta.hora}")

                    HorizontalDivider()

                    Text(alerta.descripcion)
                }
            },
            confirmButton = {

                TextButton(
                    onClick = {
                        alertaSeleccionada = null
                    }
                ) {
                    Text("Cerrar")
                }
            }
        )
    }
}

@Composable
fun EncabezadoAlertas(
    filtro: String,
    onFiltroChange: (String) -> Unit
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Blanco)
    ) {

        Column(
            modifier = Modifier.padding(20.dp)
        ) {

            Text(
                text = "Alertas",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = TextoPrincipal
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {

                listOf(
                    "Todas",
                    "Nivel",
                    "Bomba",
                    "Sensor"
                ).forEach { opcion ->

                    val seleccionado = filtro == opcion

                    OutlinedButton(
                        onClick = {
                            onFiltroChange(opcion)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(
                            horizontal = 4.dp,
                            vertical = 8.dp
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (seleccionado)
                                AzulOscuro
                            else BordeClaro
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (seleccionado)
                                AzulOscuro
                            else Blanco,
                            contentColor = if (seleccionado)
                                Blanco
                            else TextoSecundario
                        )
                    ) {

                        Text(
                            text = opcion,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = BordeClaro)
    }
}

// Datos de prueba para recrear el mockup
fun obtenerAlertasSimuladas(): List<Alerta> {

    return listOf(

        Alerta(
            id = 1,
            tipo = "Nivel",
            titulo = "Nivel bajo",
            descripcion = "Bajó a 18 %. La bomba se encendió sola.",
            dia = "HOY",
            hora = "09:14",
            gravedad = "Critica"
        ),

        Alerta(
            id = 2,
            tipo = "Bomba",
            titulo = "Llenado completo",
            descripcion = "Llegó al 90 %. Bomba apagada tras 38 min.",
            dia = "HOY",
            hora = "06:02",
            gravedad = "Correcta"
        ),

        Alerta(
            id = 3,
            tipo = "Sensor",
            titulo = "Sensor sin lectura válida",
            descripcion = "4 min fuera de rango. La bomba quedó bloqueada por seguridad.",
            dia = "AYER",
            hora = "21:47",
            gravedad = "Advertencia"
        ),

        Alerta(
            id = 4,
            tipo = "Bomba",
            titulo = "Bomba detenida",
            descripcion = "Llegó al tiempo máximo de 45 min sin alcanzar el 90 %. Revisa la fuente de agua.",
            dia = "AYER",
            hora = "13:20",
            gravedad = "Advertencia"
        ),

        Alerta(
            id = 5,
            tipo = "Nivel",
            titulo = "Nivel bajo",
            descripcion = "Bajó a 19 %. La bomba se encendió sola.",
            dia = "MARTES 24",
            hora = "07:38",
            gravedad = "Critica"
        )
    )
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun AlertasScreenPreview() {

    MiEstanqueTheme {
        AlertasScreen()
    }
}