package com.ias.transferencias.datos;

import com.ias.transferencias.programacion.domain.Beneficiario;
import com.ias.transferencias.programacion.domain.BeneficiarioRepository;
import com.ias.transferencias.programacion.domain.EstadoTransferencia;
import com.ias.transferencias.programacion.domain.TipoCuenta;
import com.ias.transferencias.programacion.domain.Transferencia;
import com.ias.transferencias.programacion.domain.TransferenciaRepository;
import com.ias.transferencias.sesion.SesionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Carga los datos de ejemplo del enunciado (cliente CLI-000731) al arrancar.
 * La base es en memoria, así que sin esto no habría nada que consultar.
 */
@Component
public class DatosEjemploCargador implements ApplicationRunner {

    public static final String CLIENTE_DEMO = "CLI-000731";

    private final BeneficiarioRepository beneficiarios;
    private final TransferenciaRepository transferencias;
    private final SesionService sesiones;
    private final String sesionDemoId;

    public DatosEjemploCargador(BeneficiarioRepository beneficiarios,
                                TransferenciaRepository transferencias,
                                SesionService sesiones,
                                @Value("${app.sesion.demo-id}") String sesionDemoId) {
        this.beneficiarios = beneficiarios;
        this.transferencias = transferencias;
        this.sesiones = sesiones;
        this.sesionDemoId = sesionDemoId;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        sesiones.iniciar(sesionDemoId, CLIENTE_DEMO);

        var b01 = beneficiario("B-01", "Arriendo apto", "Banco Cordillera", TipoCuenta.AHORROS, "40521877314", "2025-03-02T14:05:00Z");
        var b02 = beneficiario("B-02", "Mamá", "Banco del Valle", TipoCuenta.AHORROS, "0098345521", "2024-11-20T19:40:00Z");
        var b03 = beneficiario("B-03", "Colegio Sofía", "Banco Andino", TipoCuenta.CORRIENTE, "77120045893", "2026-06-11T13:15:00Z");
        var b04 = beneficiario("B-04", "Taller Rueda", "Banco del Valle", TipoCuenta.AHORROS, "0031177642", "2026-11-19T02:10:00Z");

        beneficiarios.saveAll(List.of(b01, b02, b03, b04));

        transferencias.saveAll(List.of(
                transferencia("T-101", b01, 1_800_000, "2026-11-20", "Arriendo noviembre", EstadoTransferencia.PROGRAMADA, "2026-11-10T15:22:00Z"),
                transferencia("T-102", b02, 700_000, "2026-11-20", null, EstadoTransferencia.PROGRAMADA, "2026-11-20T02:30:00Z"),
                transferencia("T-103", b03, 900_000, "2026-11-20", null, EstadoTransferencia.RECHAZADA, "2026-11-18T16:05:00Z"),
                transferencia("T-104", b02, 450_000, "2026-11-19", null, EstadoTransferencia.EJECUTADA, "2026-11-12T12:00:00Z"),
                transferencia("T-105", b04, 300_000, "2026-11-23", null, EstadoTransferencia.PROGRAMADA, "2026-11-19T03:00:00Z")
        ));
    }

    private static Beneficiario beneficiario(String id, String alias, String banco, TipoCuenta tipo,
                                             String cuenta, String inscritoEn) {
        return Beneficiario.builder()
                .id(id)
                .clienteId(CLIENTE_DEMO)
                .alias(alias)
                .banco(banco)
                .tipoCuenta(tipo)
                .numeroCuenta(cuenta)
                .inscritoEn(Instant.parse(inscritoEn))
                .build();
    }

    private static Transferencia transferencia(String id, Beneficiario beneficiario, long monto, String fecha,
                                               String concepto, EstadoTransferencia estado, String creadaEn) {
        return Transferencia.builder()
                .id(id)
                .clienteId(CLIENTE_DEMO)
                .beneficiario(beneficiario)
                .monto(monto)
                .fechaEjecucion(LocalDate.parse(fecha))
                .concepto(concepto)
                .estado(estado)
                .creadaEn(Instant.parse(creadaEn))
                .build();
    }
}
