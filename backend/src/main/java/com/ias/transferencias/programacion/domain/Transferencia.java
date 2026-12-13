package com.ias.transferencias.programacion.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
        name = "transferencia",
        uniqueConstraints = @UniqueConstraint(name = "uk_transferencia_idem", columnNames = {"cliente_id", "idempotency_key"}),
        indexes = {
                // Índice que atiende el cálculo del cupo por cliente y fecha de ejecución.
                @Index(name = "idx_transferencia_cupo", columnList = "cliente_id, fecha_ejecucion, estado"),
                @Index(name = "idx_transferencia_beneficiario", columnList = "beneficiario_id, creada_en")
        })
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class Transferencia {

    @Id
    private String id;

    @Column(name = "cliente_id", nullable = false)
    private String clienteId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "beneficiario_id", nullable = false)
    private Beneficiario beneficiario;

    @Column(nullable = false)
    private long monto;

    @Column(name = "fecha_ejecucion", nullable = false)
    private LocalDate fechaEjecucion;

    @Column(length = 40)
    private String concepto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoTransferencia estado;

    @Column(name = "creada_en", nullable = false)
    private Instant creadaEn;

    // Las transferencias de ejemplo no llegaron con Idempotency-Key.
    @Column(name = "idempotency_key")
    private String idempotencyKey;

    @Column(name = "request_hash")
    private String requestHash;
}
