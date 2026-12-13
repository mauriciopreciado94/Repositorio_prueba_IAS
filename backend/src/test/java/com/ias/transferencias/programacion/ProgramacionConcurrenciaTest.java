package com.ias.transferencias.programacion;

import com.ias.transferencias.TestFechas;
import com.ias.transferencias.comun.ApiException;
import com.ias.transferencias.programacion.domain.Beneficiario;
import com.ias.transferencias.programacion.domain.BeneficiarioRepository;
import com.ias.transferencias.programacion.domain.TipoCuenta;
import com.ias.transferencias.programacion.domain.TransferenciaRepository;
import com.ias.transferencias.programacion.dto.ProgramarTransferenciaRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static com.ias.transferencias.programacion.ReglasProducto.CUPO_DIARIO;
import static com.ias.transferencias.programacion.ReglasProducto.ESTADOS_QUE_CONSUMEN;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sin @Transactional a propósito: cada petición corre en su propia transacción, como en producción.
 */
@SpringBootTest
class ProgramacionConcurrenciaTest {

    private static final int PETICIONES_SIMULTANEAS = 40;

    @Autowired
    private ProgramacionService programacion;

    @Autowired
    private BeneficiarioRepository beneficiarios;

    @Autowired
    private TransferenciaRepository transferencias;

    @Test
    void peticionesSimultaneasNoSuperanElCupoDelDia() throws Exception {
        String cliente = "CLI-CONCURRENTE-" + UUID.randomUUID();
        String beneficiarioId = "B-" + UUID.randomUUID();
        beneficiarios.save(Beneficiario.builder()
                .id(beneficiarioId)
                .clienteId(cliente)
                .alias("Prueba concurrencia")
                .banco("Banco Cordillera")
                .tipoCuenta(TipoCuenta.AHORROS)
                .numeroCuenta("123456789")
                .inscritoEn(Instant.parse("2024-01-01T00:00:00Z"))
                .build());
        LocalDate fecha = TestFechas.diaHabilSiguiente();

        ExecutorService pool = Executors.newFixedThreadPool(PETICIONES_SIMULTANEAS);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<Boolean>> resultados = new ArrayList<>();
        try {
            for (int i = 0; i < PETICIONES_SIMULTANEAS; i++) {
                Callable<Boolean> intento = () -> {
                    salida.await();
                    try {
                        programacion.programar(cliente, UUID.randomUUID().toString(),
                                new ProgramarTransferenciaRequest(beneficiarioId, 1_000_000L, fecha.toString(), null));
                        return true;
                    } catch (ApiException e) {
                        return false;
                    }
                };
                resultados.add(pool.submit(intento));
            }
            salida.countDown();

            long exitosas = 0;
            for (Future<Boolean> resultado : resultados) {
                if (resultado.get(30, TimeUnit.SECONDS)) {
                    exitosas++;
                }
            }

            assertThat(exitosas).isEqualTo(CUPO_DIARIO / 1_000_000L);
            assertThat(transferencias.sumarCupo(cliente, fecha, ESTADOS_QUE_CONSUMEN)).isEqualTo(CUPO_DIARIO);
        } finally {
            pool.shutdownNow();
        }
    }
}
