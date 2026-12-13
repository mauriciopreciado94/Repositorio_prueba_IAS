package com.ias.transferencias.programacion.dto;

import com.ias.transferencias.programacion.domain.Beneficiario;
import com.ias.transferencias.programacion.domain.TipoCuenta;

import java.time.Instant;

public record BeneficiarioResponse(
        String id,
        String alias,
        String banco,
        TipoCuenta tipoCuenta,
        String cuentaFinal,
        Instant inscritoEn
) {
    public static BeneficiarioResponse desde(Beneficiario b) {
        String numero = b.getNumeroCuenta();
        return new BeneficiarioResponse(
                b.getId(),
                b.getAlias(),
                b.getBanco(),
                b.getTipoCuenta(),
                numero.substring(numero.length() - 4),
                b.getInscritoEn());
    }
}
