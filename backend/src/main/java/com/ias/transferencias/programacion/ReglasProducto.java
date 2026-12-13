package com.ias.transferencias.programacion;

import com.ias.transferencias.programacion.domain.EstadoTransferencia;

import java.time.Duration;
import java.time.ZoneId;
import java.util.List;

public final class ReglasProducto {

    public static final long CUPO_DIARIO = 3_000_000L;
    public static final long MONTO_MINIMO = 10_000L;
    public static final long TOPE_BENEFICIARIO_NUEVO = 500_000L;
    public static final Duration VENTANA_BENEFICIARIO_NUEVO = Duration.ofHours(24);
    public static final int DIAS_MAXIMOS_PROGRAMACION = 60;
    public static final int LARGO_MAXIMO_CONCEPTO = 40;
    public static final ZoneId ZONA_COLOMBIA = ZoneId.of("America/Bogota");

    // Las rechazadas no consumen cupo.
    public static final List<EstadoTransferencia> ESTADOS_QUE_CONSUMEN =
            List.of(EstadoTransferencia.PROGRAMADA, EstadoTransferencia.EJECUTADA);

    private ReglasProducto() {
    }
}
