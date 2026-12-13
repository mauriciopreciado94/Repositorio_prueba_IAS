package com.ias.transferencias.programacion.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TransferenciaRepository extends JpaRepository<Transferencia, String> {

    List<Transferencia> findByClienteIdAndFechaEjecucionOrderByCreadaEnAsc(String clienteId, LocalDate fecha);

    Optional<Transferencia> findByClienteIdAndIdempotencyKey(String clienteId, String idempotencyKey);

    @Query("""
            select coalesce(sum(t.monto), 0) from Transferencia t
            where t.clienteId = :clienteId and t.fechaEjecucion = :fecha and t.estado in :estados
            """)
    long sumarCupo(@Param("clienteId") String clienteId,
                   @Param("fecha") LocalDate fecha,
                   @Param("estados") Collection<EstadoTransferencia> estados);

    @Query("""
            select coalesce(sum(t.monto), 0) from Transferencia t
            where t.beneficiario.id = :beneficiarioId and t.creadaEn >= :desde and t.creadaEn < :hasta
              and t.estado in :estados
            """)
    long sumarPorBeneficiarioEntre(@Param("beneficiarioId") String beneficiarioId,
                                   @Param("desde") Instant desde,
                                   @Param("hasta") Instant hasta,
                                   @Param("estados") Collection<EstadoTransferencia> estados);
}
