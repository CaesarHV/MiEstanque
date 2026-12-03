package com.example.miestanque.model

data class Alerta(
    val id: Int,
    val tipo: String,
    val titulo: String,
    val descripcion: String,
    val dia: String,
    val hora: String,
    val gravedad: String
)