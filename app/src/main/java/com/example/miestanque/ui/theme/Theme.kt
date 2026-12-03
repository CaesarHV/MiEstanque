package com.example.miestanque.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val MiEstanqueColorScheme = lightColorScheme(
    primary = AzulOscuro,
    onPrimary = Blanco,
    secondary = Turquesa,
    onSecondary = Blanco,
    tertiary = Verde,
    background = FondoClaro,
    onBackground = TextoPrincipal,
    surface = Blanco,
    onSurface = TextoPrincipal,
    surfaceVariant = FondoSecundario,
    onSurfaceVariant = TextoSecundario,
    outline = BordeClaro,
    error = Naranja,
    onError = Blanco
)

@Composable
fun MiEstanqueTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MiEstanqueColorScheme,
        typography = Typography,
        content = content
    )
}