package com.example.miestanque.repository

import com.google.firebase.auth.FirebaseAuth

class AuthRepository(private val auth: FirebaseAuth = FirebaseAuth.getInstance()) {
    val currentUser
        get() = auth.currentUser

    fun ingresar(correo: String, clave: String) =
        auth.signInWithEmailAndPassword(correo, clave)

    fun registrar(correo: String, clave: String) =
        auth.createUserWithEmailAndPassword(correo, clave)

    fun recuperarClave(correo: String) = auth.sendPasswordResetEmail(correo)

    fun cerrarSesion() {
        TokenEstanque.limpiar()
        auth.signOut()
    }
}
