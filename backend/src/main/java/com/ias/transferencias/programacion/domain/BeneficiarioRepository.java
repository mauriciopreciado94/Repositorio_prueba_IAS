package com.ias.transferencias.programacion.domain;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BeneficiarioRepository extends JpaRepository<Beneficiario, String> {

    List<Beneficiario> findByClienteIdOrderByIdAsc(String clienteId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Beneficiario b where b.clienteId = :clienteId order by b.id")
    List<Beneficiario> bloquearPorCliente(@Param("clienteId") String clienteId);
}
