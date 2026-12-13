package com.ias.transferencias.programacion.dto;

public record ProgramarTransferenciaResponse(
        TransferenciaResponse transferencia,
        long cupoDisponible
) {
}
