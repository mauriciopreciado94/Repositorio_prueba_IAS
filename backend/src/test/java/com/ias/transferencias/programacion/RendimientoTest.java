package com.ias.transferencias.programacion;

import com.ias.transferencias.TestFechas;
import com.ias.transferencias.programacion.domain.Beneficiario;
import com.ias.transferencias.programacion.domain.BeneficiarioRepository;
import com.ias.transferencias.programacion.domain.EstadoTransferencia;
import com.ias.transferencias.programacion.domain.TipoCuenta;
import com.ias.transferencias.programacion.domain.Transferencia;
import com.ias.transferencias.programacion.domain.TransferenciaRepository;
import com.ias.transferencias.sesion.SesionService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Genera el volumen del enunciado (50.000 transferencias, 500 clientes) y mide el p95
 * con 20 peticiones concurrentes. Se corre con: .\gradlew.bat rendimiento
 */
@Tag("rendimiento")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RendimientoTest {

    private static final int CLIENTES = 500;
    private static final int TRANSFERENCIAS_POR_CLIENTE = 100;
    private static final int HILOS = 20;
    private static final int PETICIONES = 4_000;
    private static final long P95_POST_MS = 300;
    private static final long P95_GET_MS = 200;

    @LocalServerPort
    private int puerto;

    @Autowired
    private BeneficiarioRepository beneficiarios;

    @Autowired
    private TransferenciaRepository transferencias;

    @Autowired
    private SesionService sesiones;

    @Autowired
    private TransactionTemplate tx;

    @Test
    void p95DeLosEndpointsCumpleElObjetivo() throws Exception {
        generarVolumen();
        registrarSesiones();

        List<LocalDate> dias = TestFechas.diasHabiles(60);
        HttpClient http = HttpClient.newHttpClient();
        ExecutorService pool = Executors.newFixedThreadPool(HILOS);
        List<Future<List<Medicion>>> trabajos = new ArrayList<>();
        try {
            for (int i = 0; i < HILOS; i++) {
                long semilla = i;
                trabajos.add(pool.submit(() -> lanzarPeticiones(PETICIONES / HILOS, semilla, dias, http)));
            }
            List<Medicion> todas = new ArrayList<>();
            for (Future<List<Medicion>> trabajo : trabajos) {
                todas.addAll(trabajo.get());
            }

            List<Long> post = tiempos(todas, true);
            List<Long> get = tiempos(todas, false);
            long p95Post = p95(post);
            long p95Get = p95(get);
            System.out.printf("RENDIMIENTO clientes=%d transferencias=%d hilos=%d%n", CLIENTES,
                    CLIENTES * TRANSFERENCIAS_POR_CLIENTE, HILOS);
            System.out.printf("RENDIMIENTO POST /transferencias n=%d p95=%d ms (objetivo <= %d)%n",
                    post.size(), p95Post, P95_POST_MS);
            System.out.printf("RENDIMIENTO GET /programacion n=%d p95=%d ms (objetivo <= %d)%n",
                    get.size(), p95Get, P95_GET_MS);

            assertThat(todas.stream().filter(m -> m.estado() >= 500).count()).isZero();
            assertThat(p95Post).isLessThanOrEqualTo(P95_POST_MS);
            assertThat(p95Get).isLessThanOrEqualTo(P95_GET_MS);
        } finally {
            pool.shutdownNow();
        }
    }

    private void generarVolumen() {
        List<LocalDate> dias = TestFechas.diasHabiles(60);
        Random random = new Random(42);
        Instant ahora = Instant.now();
        for (int c = 0; c < CLIENTES; c++) {
            final int indice = c;
            final String cliente = cliente(c);
            tx.executeWithoutResult(estado -> {
                List<Beneficiario> susBeneficiarios = List.of(
                        beneficiario(indice, 1, cliente, ahora.minus(400, ChronoUnit.DAYS)),
                        beneficiario(indice, 2, cliente, ahora.minus(200, ChronoUnit.DAYS)));
                beneficiarios.saveAll(susBeneficiarios);

                List<Transferencia> lote = new ArrayList<>();
                for (int t = 0; t < TRANSFERENCIAS_POR_CLIENTE; t++) {
                    lote.add(Transferencia.builder()
                            .id("T-P" + indice + "-" + t)
                            .clienteId(cliente)
                            .beneficiario(susBeneficiarios.get(t % 2))
                            .monto(10_000L + random.nextInt(20) * 1_000L)
                            .fechaEjecucion(dias.get(random.nextInt(dias.size())))
                            .estado(EstadoTransferencia.PROGRAMADA)
                            .creadaEn(ahora.minus(random.nextInt(30), ChronoUnit.DAYS))
                            .build());
                }
                transferencias.saveAll(lote);
            });
        }
    }

    // Se registran al final para que no expiren por inactividad mientras se generan los datos.
    private void registrarSesiones() {
        for (int c = 0; c < CLIENTES; c++) {
            sesiones.iniciar(sesion(c), cliente(c));
        }
    }

    private List<Medicion> lanzarPeticiones(int cantidad, long semilla, List<LocalDate> dias, HttpClient http)
            throws Exception {
        Random random = new Random(semilla);
        List<Medicion> mediciones = new ArrayList<>();
        String base = "http://localhost:" + puerto + "/api/v1";
        for (int i = 0; i < cantidad; i++) {
            int c = random.nextInt(CLIENTES);
            boolean esPost = random.nextBoolean();
            HttpRequest peticion;
            if (esPost) {
                String cuerpo = """
                        {"beneficiarioId":"%s","monto":%d,"fechaEjecucion":"%s"}
                        """.formatted(beneficiarioId(c, 1 + random.nextInt(2)),
                        10_000L + random.nextInt(20) * 1_000L,
                        dias.get(random.nextInt(dias.size())));
                peticion = HttpRequest.newBuilder(URI.create(base + "/transferencias"))
                        .header(SesionService.ENCABEZADO, sesion(c))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(cuerpo))
                        .build();
            } else {
                LocalDate fecha = dias.get(random.nextInt(dias.size()));
                peticion = HttpRequest.newBuilder(URI.create(base + "/programacion?fecha=" + fecha))
                        .header(SesionService.ENCABEZADO, sesion(c))
                        .GET()
                        .build();
            }
            long inicio = System.nanoTime();
            HttpResponse<Void> respuesta = http.send(peticion, HttpResponse.BodyHandlers.discarding());
            long ms = (System.nanoTime() - inicio) / 1_000_000;
            mediciones.add(new Medicion(esPost, ms, respuesta.statusCode()));
        }
        return mediciones;
    }

    private static List<Long> tiempos(List<Medicion> mediciones, boolean post) {
        return mediciones.stream().filter(m -> m.post() == post).map(Medicion::ms).toList();
    }

    private static long p95(List<Long> tiempos) {
        List<Long> ordenados = tiempos.stream().sorted().toList();
        int indice = (int) Math.ceil(0.95 * ordenados.size()) - 1;
        return ordenados.get(indice);
    }

    private static Beneficiario beneficiario(int cliente, int numero, String clienteId, Instant inscritoEn) {
        return Beneficiario.builder()
                .id(beneficiarioId(cliente, numero))
                .clienteId(clienteId)
                .alias("Beneficiario " + numero)
                .banco("Banco Cordillera")
                .tipoCuenta(TipoCuenta.AHORROS)
                .numeroCuenta("5000" + cliente + numero + "123")
                .inscritoEn(inscritoEn)
                .build();
    }

    private static String cliente(int c) {
        return "CLI-P%04d".formatted(c);
    }

    private static String sesion(int c) {
        return "sesion-perf-" + c;
    }

    private static String beneficiarioId(int cliente, int numero) {
        return "B-P%04d-%d".formatted(cliente, numero);
    }

    private record Medicion(boolean post, long ms, int estado) {
    }
}
