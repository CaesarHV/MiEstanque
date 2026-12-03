package com.example.miestanque

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.miestanque.ui.theme.*
import android.content.Intent
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay

class SplashActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MiEstanqueTheme {

                SplashScreen()

                LaunchedEffect(Unit) {

                    delay(1800)

                    val preferencias = getSharedPreferences(
                        "miestanque_demo",
                        MODE_PRIVATE
                    )

                    val vinculado = preferencias.getBoolean(
                        "vinculado",
                        false
                    )

                    val destino = if (vinculado) {
                        DashboardActivity::class.java
                    } else {
                        VinculacionActivity::class.java
                    }

                    startActivity(
                        Intent(this@SplashActivity, destino)
                    )

                    finish()
                }
            }
        }
    }
}

@Composable
fun SplashScreen() {

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FondoClaro)
            .safeDrawingPadding()
            .padding(24.dp)
    ) {

        // Identidad de la aplicación
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-55).dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Image(
                painter = painterResource(R.drawable.logo_miestanque),
                contentDescription = "Logotipo de MiEstanque",
                modifier = Modifier.size(110.dp, 120.dp)
            )

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = "MiEstanque",
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                color = TextoPrincipal
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Nivel de agua y llenado\n" +
                        "automático, sin subir a mirar",
                fontSize = 16.sp,
                lineHeight = 24.sp,
                color = TextoSecundario,
                textAlign = TextAlign.Center
            )
        }

        // Indicador de carga y versión
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            LinearProgressIndicator(
                progress = { 0.38f },
                modifier = Modifier
                    .width(150.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(8.dp)),
                color = Turquesa,
                trackColor = AzulOscuro
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Buscando el sensor vinculado...",
                color = TextoSecundario,
                fontSize = 16.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = "v0.1",
                color = TextoSecundario,
                fontSize = 12.sp
            )
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun SplashScreenPreview() {
    MiEstanqueTheme {
        SplashScreen()
    }
}