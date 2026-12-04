package com.example.miestanque.model

import kotlin.math.ceil

internal const val VELOCIDAD_VIRTUAL = 10.0
internal const val INTERVALO_VIRTUAL_MS = 2_000L
private const val MANUAL_MS = 15_000L
private const val AUTO_MS = 20_000L
private const val PAUSA_MS = 30_000L
private const val BLOQUEO_MS = 30_000L
private const val NIVEL_ENCENDIDO = 20.0
private const val NIVEL_APAGADO = 90.0

internal fun requiereAvanceVirtual(medicion: Medicion?): Boolean =
    medicion == null || medicion.rele != "OFF" || medicion.modo == "PAUSA" ||
        (medicion.modo == "AUTO" && medicion.porcentaje <= NIVEL_ENCENDIDO)

internal data class EstadoVirtual(
    val medicion: Medicion,
    val venceMs: Long = 0,
    val bloqueoHastaMs: Long = 0,
    val ultimaMuestraMs: Long = 0
) {
    init {
        require(medicion.origen == OrigenEstanque.SIMULACION)
    }

    // Los estados anteriores a los temporizadores se normalizan al volver a consultarlos.
    fun normalizar(ahora: Long): EstadoVirtual {
        val duracion = when {
            medicion.modo == "PAUSA" -> PAUSA_MS
            medicion.modo == "MANUAL" -> MANUAL_MS
            medicion.rele == "ON" -> AUTO_MS
            else -> 0
        }
        return copy(
            venceMs = if (duracion > 0) ahora + duracion else 0,
            bloqueoHastaMs = if (medicion.rele == "BLOQ") ahora + BLOQUEO_MS else 0
        )
    }

    fun cambiar(accion: AccionVirtual?, valor: Double?, ahora: Long, conexionContinuaMs: Long = 0): EstadoVirtual {
        val anterior = medicion
        var porcentaje = if (accion == AccionVirtual.NIVEL) requireNotNull(valor) else anterior.porcentaje
        val capacidad = if (accion == AccionVirtual.CAP) requireNotNull(valor) else anterior.capacidadL
        require(porcentaje in 0.0..100.0 && capacidadValida(capacidad))

        var modo = anterior.modo
        var llenando = anterior.rele == "ON"
        var vence = venceMs
        var bloqueo = bloqueoHastaMs.takeIf { it > ahora && porcentaje < NIVEL_APAGADO } ?: 0

        if (vence > 0 && ahora >= vence) {
            if (modo == "AUTO" && llenando && porcentaje < NIVEL_APAGADO && ahora < vence + BLOQUEO_MS) {
                bloqueo = vence + BLOQUEO_MS
            }
            modo = "AUTO"
            llenando = false
            vence = 0
        }

        if (accion == AccionVirtual.OFF) {
            modo = "PAUSA"
            llenando = false
            vence = ahora + PAUSA_MS
        } else {
            when (accion) {
                AccionVirtual.ON -> {
                    require(bloqueo == 0L) { "El relé virtual está bloqueado temporalmente" }
                    require(porcentaje < NIVEL_APAGADO) { "El nivel alcanzó el umbral de apagado" }
                    modo = "MANUAL"
                    llenando = true
                    vence = ahora + MANUAL_MS
                }
                AccionVirtual.AUTO -> {
                    if (modo != "AUTO") {
                        llenando = false
                        vence = 0
                    }
                    modo = "AUTO"
                }
                null -> if (llenando) {
                    // El último PUT confirmado delimita un único intervalo para todos los clientes.
                    val desde = anterior.sincronizadaMs ?: anterior.capturadaMs
                    val hastaLleno = ceil((NIVEL_APAGADO - porcentaje) * 1000 / VELOCIDAD_VIRTUAL).toLong()
                    val intervalo = hastaLleno.coerceIn(1, INTERVALO_VIRTUAL_MS)
                    if (minOf(ahora - desde, conexionContinuaMs) >= intervalo) {
                        porcentaje = if (intervalo == hastaLleno) NIVEL_APAGADO
                            else minOf(NIVEL_APAGADO, porcentaje + VELOCIDAD_VIRTUAL * intervalo / 1000)
                    }
                }
                else -> Unit
            }

            if (porcentaje >= NIVEL_APAGADO) {
                llenando = false
                if (modo != "PAUSA") {
                    modo = "AUTO"
                    vence = 0
                }
            } else if (modo == "AUTO" && bloqueo == 0L && !llenando && porcentaje <= NIVEL_ENCENDIDO) {
                llenando = true
                vence = ahora + AUTO_MS
            }
        }

        val rele = when {
            bloqueo > 0 -> "BLOQ"
            llenando -> "ON"
            else -> "OFF"
        }
        val nueva = anterior.copy(
            porcentaje = porcentaje,
            capacidadL = capacidad,
            litros = capacidad * (porcentaje / 100),
            distanciaCm = 30.0 - 25.0 * porcentaje / 100,
            nivel = nivelSimulado(porcentaje, anterior.nivel),
            modo = modo,
            rele = rele
        )
        if (nueva == anterior && vence == venceMs && bloqueo == bloqueoHastaMs) return this
        return copy(
            medicion = nueva.copy(capturadaMs = ahora, sincronizadaMs = null),
            venceMs = vence,
            bloqueoHastaMs = bloqueo
        )
    }

    fun guardarMuestra(anterior: EstadoVirtual, accion: AccionVirtual?, ahora: Long): Boolean =
        accion != null || medicion.rele != anterior.medicion.rele ||
            medicion.modo != anterior.medicion.modo || medicion.nivel != anterior.medicion.nivel ||
            ahora - anterior.ultimaMuestraMs >= 6_000
}
