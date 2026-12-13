package com.ias.transferencias.programacion.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface TransferenciaRepository extends JpaRepository<Transferencia, String> {

    List<Transferencia> findByClienteIdAndFechaEjecucionOrderByCreadaEnAsc(String clienteId, LocalDate fecha);
}
