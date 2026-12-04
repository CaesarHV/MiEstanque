package com.example.miestanque.model

import kotlin.math.abs

internal enum class OrigenEstanque(val ruta: String) {
    FISICO("fisico"), SIMULACION("simulacion")
}

internal data class Medicion(
    val distanciaCm: Double,
    val porcentaje: Double,
    val litros: Double,
    val capacidadL: Double,
    val nivel: String,
    val rele: String,
    val modo: String,
    val capturadaMs: Long,
    val origen: OrigenEstanque,
    val sincronizadaMs: Long? = null
) {
    fun valida() = distanciaCm in 0.0..400.0 && porcentaje in 0.0..100.0 &&
        capacidadValida(capacidadL) && litros in 0.0..capacidadL &&
        nivel in setOf("BAJO", "MEDIO", "NORMAL") && rele in setOf("ON", "OFF", "BLOQ") &&
        modo in setOf("AUTO", "MANUAL", "PAUSA") && capturadaMs > 0

    companion object {
        fun fisica(estado: EstadoEstanque, ahora: Long): Medicion? {
            if (!estado.vigente() || !estado.sensorValido) return null
            return Medicion(
                estado.distanciaCm ?: return null, estado.porcentaje ?: return null,
                estado.litros ?: return null, estado.capacidadL ?: return null,
                estado.estado, estado.bomba, estado.modo, ahora - estado.edadMs,
                OrigenEstanque.FISICO
            ).takeIf { it.valida() }
        }
    }
}

internal fun capacidadValida(litros: Double) = litros in 0.1..100000.0

internal fun nivelSimulado(porcentaje: Double, anterior: String): String {
    require(porcentaje in 0.0..100.0)
    return when (anterior) {
        "BAJO" -> when {
            porcentaje > 63 -> "NORMAL"
            porcentaje > 23 -> "MEDIO"
            else -> "BAJO"
        }
        "MEDIO" -> when {
            porcentaje < 17 -> "BAJO"
            porcentaje > 63 -> "NORMAL"
            else -> "MEDIO"
        }
        "NORMAL" -> when {
            porcentaje < 17 -> "BAJO"
            porcentaje < 57 -> "MEDIO"
            else -> "NORMAL"
        }
        else -> when {
            porcentaje <= 20 -> "BAJO"
            porcentaje > 60 -> "NORMAL"
            else -> "MEDIO"
        }
    }
}

internal enum class AccionVirtual { NIVEL, ON, OFF, AUTO, CAP }

internal fun simulacionInicial(ahora: Long): Medicion =
    simular(Medicion(30.0, 0.0, 0.0, 1.0, "BAJO", "OFF", "AUTO", ahora, OrigenEstanque.SIMULACION),
        AccionVirtual.NIVEL, 0.0, ahora)

internal fun simular(anterior: Medicion, accion: AccionVirtual, valor: Double?, ahora: Long): Medicion =
    EstadoVirtual(anterior).normalizar(ahora).cambiar(accion, valor, ahora).medicion

internal enum class EventoEstanque(val titulo: String) {
    NIVEL_BAJO("Nivel bajo"), NIVEL_RECUPERADO("Nivel recuperado"), RELE_BLOQUEADO("Relé bloqueado"),
    ESP32_PERDIDO("Comunicación con ESP32 perdida"), ESP32_RECUPERADO("Comunicación con ESP32 recuperada")
}

internal fun eventos(
    anterior: Medicion?, actual: Medicion?, espAntes: Boolean? = null, espAhora: Boolean? = null
): List<EventoEstanque> = buildList {
    if (espAntes == true && espAhora == false) add(EventoEstanque.ESP32_PERDIDO)
    if (espAntes == false && espAhora == true) add(EventoEstanque.ESP32_RECUPERADO)
    if (actual != null) {
        if (actual.nivel == "BAJO" && anterior?.nivel != "BAJO") add(EventoEstanque.NIVEL_BAJO)
        if (anterior?.nivel == "BAJO" && actual.nivel != "BAJO") add(EventoEstanque.NIVEL_RECUPERADO)
        if (actual.rele == "BLOQ" && anterior?.rele != "BLOQ") add(EventoEstanque.RELE_BLOQUEADO)
    }
}

internal fun muestraRelevante(anterior: Medicion?, actual: Medicion): Boolean =
    anterior == null || (actual.capturadaMs > anterior.capturadaMs &&
        (actual.capturadaMs - anterior.capturadaMs >= 30_000 ||
            abs(actual.porcentaje - anterior.porcentaje) >= 5 || actual.nivel != anterior.nivel ||
            actual.rele != anterior.rele || actual.modo != anterior.modo || actual.capacidadL != anterior.capacidadL))

internal fun <T> paraOrigen(origen: OrigenEstanque, fisico: () -> T, simulacion: () -> T): T =
    when (origen) {
        OrigenEstanque.FISICO -> fisico()
        OrigenEstanque.SIMULACION -> simulacion()
    }
