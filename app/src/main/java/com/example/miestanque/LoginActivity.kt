package com.example.miestanque

import android.os.Bundle
import android.util.Patterns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.miestanque.repository.AuthRepository
import com.example.miestanque.ui.theme.*
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException

class LoginActivity : ComponentActivity() {
    private val authRepository by lazy { AuthRepository() }
    private var operacion by mutableStateOf<OperacionPendiente?>(null)
    private var mensaje by mutableStateOf<MensajeLogin?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        operacion = lastCustomNonConfigurationInstance as? OperacionPendiente
        enableEdgeToEdge()

        setContent {
            MiEstanqueTheme {
                LoginScreen(
                    cargando = operacion != null,
                    mensaje = mensaje,
                    onLimpiarMensaje = { mensaje = null },
                    onEnviar = ::enviar
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val pendiente = operacion
        val uid = authRepository.currentUser?.uid
        if (pendiente != null) {
            observar(pendiente)
        } else if (uid != null) {
            abrirDestinoSesion(uid)
        }
    }

    // Conserva solo la tarea en curso cuando se recrea la pantalla.
    override fun onRetainCustomNonConfigurationInstance(): Any? = operacion

    private fun enviar(modo: ModoLogin, correoIngresado: String, clave: String, confirmacion: String) {
        if (operacion != null || isFinishing) return

        val correo = correoIngresado.trim()
        val error = when {
            !Patterns.EMAIL_ADDRESS.matcher(correo).matches() ->
                "Ingresa un correo electrónico válido."
            modo != ModoLogin.Recuperar && clave.isBlank() ->
                "Ingresa tu contraseña."
            modo == ModoLogin.Registro && clave != confirmacion ->
                "Las contraseñas deben coincidir."
            else -> null
        }

        if (error != null) {
            mensaje = MensajeLogin(error, esError = true)
            return
        }

        mensaje = null
        val tarea = when (modo) {
            ModoLogin.Ingreso -> authRepository.ingresar(correo, clave)
            ModoLogin.Registro -> authRepository.registrar(correo, clave)
            ModoLogin.Recuperar -> authRepository.recuperarClave(correo)
        }
        val pendiente = OperacionPendiente(modo, tarea)
        operacion = pendiente
        observar(pendiente)
    }

    private fun observar(pendiente: OperacionPendiente) {
        pendiente.tarea.addOnCompleteListener(this) { resultado ->
            if (operacion !== pendiente || isFinishing) return@addOnCompleteListener

            operacion = null
            val error = resultado.exception
            if (pendiente.modo == ModoLogin.Recuperar &&
                (resultado.isSuccessful || error is FirebaseAuthInvalidUserException)
            ) {
                mensaje = MensajeLogin(
                    "Si existe una cuenta para ese correo, recibirás instrucciones para recuperar tu contraseña.",
                    esError = false
                )
                return@addOnCompleteListener
            }

            val uid = authRepository.currentUser?.uid
            if (resultado.isSuccessful && uid != null) {
                abrirDestinoSesion(uid)
            } else {
                mensaje = MensajeLogin(mensajeError(pendiente.modo, error), esError = true)
            }
        }
    }

    private fun mensajeError(modo: ModoLogin, error: Exception?): String = when {
        error is FirebaseNetworkException -> "Sin conexión. Revisa tu acceso a internet e intenta de nuevo."
        error is FirebaseTooManyRequestsException -> "Hubo demasiados intentos. Espera unos minutos e inténtalo de nuevo."
        error is FirebaseAuthWeakPasswordException ->
            "La contraseña no cumple la política de seguridad. Prueba una más larga y combina mayúsculas, minúsculas, números y símbolos."
        modo == ModoLogin.Ingreso -> "No pudimos iniciar sesión. Revisa el correo y la contraseña."
        modo == ModoLogin.Registro ->
            "No pudimos crear la cuenta. Revisa el correo y los requisitos de contraseña, o intenta recuperar el acceso."
        else -> "No pudimos procesar la solicitud. Intenta de nuevo."
    }
}

private enum class ModoLogin { Ingreso, Registro, Recuperar }

private data class OperacionPendiente(val modo: ModoLogin, val tarea: Task<*>)

private data class MensajeLogin(val texto: String, val esError: Boolean)

@Composable
private fun LoginScreen(
    cargando: Boolean,
    mensaje: MensajeLogin?,
    onLimpiarMensaje: () -> Unit,
    onEnviar: (ModoLogin, String, String, String) -> Unit
) {
    var modo by rememberSaveable { mutableStateOf(ModoLogin.Ingreso) }
    var correo by remember { mutableStateOf("") }
    var clave by remember { mutableStateOf("") }
    var confirmacion by remember { mutableStateOf("") }
    var mostrarClave by remember { mutableStateOf(false) }

    fun cambiarModo(destino: ModoLogin) {
        modo = destino
        clave = ""
        confirmacion = ""
        mostrarClave = false
        onLimpiarMensaje()
    }

    BackHandler(enabled = cargando || modo != ModoLogin.Ingreso) {
        if (!cargando) cambiarModo(ModoLogin.Ingreso)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FondoClaro)
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Image(
            painter = painterResource(R.drawable.logo_miestanque),
            contentDescription = "Logotipo de MiEstanque",
            modifier = Modifier.size(90.dp)
        )
        Text("MiEstanque", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = TextoPrincipal)

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Blanco)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val titulo = when (modo) {
                    ModoLogin.Ingreso -> "Iniciar sesión"
                    ModoLogin.Registro -> "Crear cuenta"
                    ModoLogin.Recuperar -> "Recuperar contraseña"
                }
                Text(titulo, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextoPrincipal)

                OutlinedTextField(
                    value = correo,
                    onValueChange = { correo = it },
                    label = { Text("Correo electrónico") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    enabled = !cargando,
                    modifier = Modifier.fillMaxWidth()
                )

                if (modo != ModoLogin.Recuperar) {
                    val transformacion = if (mostrarClave) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    }
                    OutlinedTextField(
                        value = clave,
                        onValueChange = { clave = it },
                        label = { Text("Contraseña") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        visualTransformation = transformacion,
                        trailingIcon = {
                            TextButton(onClick = { mostrarClave = !mostrarClave }, enabled = !cargando) {
                                Text(if (mostrarClave) "Ocultar" else "Ver")
                            }
                        },
                        singleLine = true,
                        enabled = !cargando,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (modo == ModoLogin.Registro) {
                        OutlinedTextField(
                            value = confirmacion,
                            onValueChange = { confirmacion = it },
                            label = { Text("Confirmar contraseña") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            visualTransformation = transformacion,
                            singleLine = true,
                            enabled = !cargando,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (cargando) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (mensaje != null) {
                    Text(
                        text = mensaje.texto,
                        color = if (mensaje.esError) Naranja else TextoPrincipal,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }

                Button(
                    onClick = { onEnviar(modo, correo, clave, confirmacion) },
                    enabled = !cargando,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                ) {
                    Text(
                        when (modo) {
                            ModoLogin.Ingreso -> "Ingresar"
                            ModoLogin.Registro -> "Crear cuenta"
                            ModoLogin.Recuperar -> "Enviar instrucciones"
                        }
                    )
                }

                if (modo == ModoLogin.Ingreso) {
                    TextButton(onClick = { cambiarModo(ModoLogin.Registro) }, enabled = !cargando) {
                        Text("Crear cuenta")
                    }
                    TextButton(onClick = { cambiarModo(ModoLogin.Recuperar) }, enabled = !cargando) {
                        Text("Olvidé mi contraseña")
                    }
                } else {
                    TextButton(onClick = { cambiarModo(ModoLogin.Ingreso) }, enabled = !cargando) {
                        Text("Volver a iniciar sesión")
                    }
                }
            }
        }
    }
}
