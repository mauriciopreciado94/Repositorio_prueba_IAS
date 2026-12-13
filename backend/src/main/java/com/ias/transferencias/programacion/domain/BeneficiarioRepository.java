package com.ias.transferencias.programacion.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BeneficiarioRepository extends JpaRepository<Beneficiario, String> {

    List<Beneficiario> findByClienteIdOrderByIdAsc(String clienteId);

    Optional<Beneficiario> findByIdAndClienteId(String id, String clienteId);
}
