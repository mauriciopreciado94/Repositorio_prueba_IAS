package com.ias.transferencias.programacion.dto;

import com.ias.transferencias.programacion.domain.EstadoTransferencia;
import com.ias.transferencias.programacion.domain.Transferencia;

import java.time.Instant;
import java.time.LocalDate;

public record TransferenciaResponse(
        String id,
        String beneficiarioId,
        long monto,
        LocalDate fechaEjecucion,
        String concepto,
        EstadoTransferencia estado,
        Instant creadaEn
) {
    public static TransferenciaResponse desde(Transferencia t) {
        return new TransferenciaResponse(
                t.getId(),
                t.getBeneficiario().getId(),
                t.getMonto(),
                t.getFechaEjecucion(),
                t.getConcepto(),
                t.getEstado(),
                t.getCreadaEn());
    }
}
