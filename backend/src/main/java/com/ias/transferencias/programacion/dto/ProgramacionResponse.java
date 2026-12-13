package com.ias.transferencias.programacion.dto;

import java.time.LocalDate;
import java.util.List;

public record ProgramacionResponse(
        LocalDate fecha,
        long cupoDiario,
        long cupoDisponible,
        List<BeneficiarioResponse> beneficiarios,
        List<TransferenciaResponse> transferencias
) {
}
