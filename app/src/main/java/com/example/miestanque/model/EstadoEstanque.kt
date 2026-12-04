package com.example.miestanque.model

data class EstadoEstanque(
    val conectado: Boolean,
    val edadMs: Long,
    val distanciaCm: Double?,
    val porcentaje: Double?,
    val litros: Double?,
    val capacidadL: Double?,
    val estado: String,
    val bomba: String,
    val modo: String
) {
    fun vigente(edadActualMs: Long = edadMs): Boolean = conectado && edadActualMs < 3000

    val sensorValido: Boolean
        get() = estado !in setOf("INICIO", "ERROR") &&
            distanciaCm != null && porcentaje != null && litros != null

    val tieneLectura: Boolean
        get() = conectado || edadMs > 0
}

data class ResultadoComando(val ok: Boolean, val codigo: String, val mensaje: String)
