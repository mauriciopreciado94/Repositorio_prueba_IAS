package com.ias.transferencias.programacion.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "beneficiario", indexes = @Index(name = "idx_beneficiario_cliente", columnList = "cliente_id"))
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class Beneficiario {

    @Id
    private String id;

    @Column(name = "cliente_id", nullable = false)
    private String clienteId;

    @Column(nullable = false)
    private String alias;

    @Column(nullable = false)
    private String banco;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_cuenta", nullable = false)
    private TipoCuenta tipoCuenta;

    // Dato sensible: la API solo expone los últimos 4 dígitos.
    @Column(name = "numero_cuenta", nullable = false)
    private String numeroCuenta;

    @Column(name = "inscrito_en", nullable = false)
    private Instant inscritoEn;
}
