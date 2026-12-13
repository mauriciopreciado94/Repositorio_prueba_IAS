package com.ias.transferencias.programacion;

import com.ias.transferencias.TestFechas;
import com.ias.transferencias.programacion.domain.Beneficiario;
import com.ias.transferencias.programacion.domain.BeneficiarioRepository;
import com.ias.transferencias.programacion.domain.TipoCuenta;
import com.ias.transferencias.sesion.SesionService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static com.ias.transferencias.programacion.ReglasProducto.ZONA_COLOMBIA;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Transaccional: cada prueba se revierte y no ensucia los datos de CLI-000731.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProgramacionApiTest {

    private static final String SESION_DEMO = "sesion-demo-cli-000731";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SesionService sesiones;

    @Autowired
    private BeneficiarioRepository beneficiarios;

    @Test
    void consultaDevuelveElCupoDeLaFechaSinCuentaCompleta() throws Exception {
        mvc.perform(get("/api/v1/programacion").param("fecha", "2026-11-20")
                        .header(SesionService.ENCABEZADO, SESION_DEMO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cupoDisponible").value(500000))
                .andExpect(jsonPath("$.beneficiarios[0].cuentaFinal").value("7314"))
                .andExpect(content().string(not(containsString("40521877314"))));
    }

    @Test
    void mismaClaveYMismoCuerpoDevuelveLaMismaTransferencia() throws Exception {
        String clave = UUID.randomUUID().toString();
        String cuerpo = cuerpo("B-01", 250_000, TestFechas.diaHabilSiguiente());

        String primera = mvc.perform(programar(clave, cuerpo))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(primera, "$.transferencia.id");

        mvc.perform(programar(clave, cuerpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transferencia.id").value(id));
    }

    @Test
    void mismaClaveConOtroCuerpoEsConflicto() throws Exception {
        String clave = UUID.randomUUID().toString();
        LocalDate fecha = TestFechas.diaHabilSiguiente();
        mvc.perform(programar(clave, cuerpo("B-01", 250_000, fecha))).andExpect(status().isCreated());

        mvc.perform(programar(clave, cuerpo("B-01", 260_000, fecha)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("IDEMPOTENCIA_CONFLICTO"));
    }

    @Test
    void rechazaLaTransferenciaQueSuperaElCupoDelDia() throws Exception {
        LocalDate fecha = TestFechas.diaHabilSiguiente();
        mvc.perform(programar(UUID.randomUUID().toString(), cuerpo("B-01", 2_000_000, fecha)))
                .andExpect(status().isCreated());

        mvc.perform(programar(UUID.randomUUID().toString(), cuerpo("B-02", 1_500_000, fecha)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo").value("CUPO_EXCEDIDO"));
    }

    @Test
    void rechazaFechasHoyYMasDeSesentaDias() throws Exception {
        LocalDate hoy = LocalDate.now(ZONA_COLOMBIA);

        mvc.perform(programar(UUID.randomUUID().toString(), cuerpo("B-01", 50_000, hoy)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo").value("FECHA_INVALIDA"));

        mvc.perform(programar(UUID.randomUUID().toString(), cuerpo("B-01", 50_000, hoy.plusDays(61))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo").value("FECHA_INVALIDA"));
    }

    @Test
    void beneficiarioRecienInscritoTieneTopeDe500000EnSusPrimeras24Horas() throws Exception {
        String cliente = "CLI-NUEVO-" + UUID.randomUUID();
        String sesion = "sesion-" + UUID.randomUUID();
        sesiones.iniciar(sesion, cliente);
        beneficiarios.save(Beneficiario.builder()
                .id("B-NUEVO")
                .clienteId(cliente)
                .alias("Recién inscrito")
                .banco("Banco Andino")
                .tipoCuenta(TipoCuenta.AHORROS)
                .numeroCuenta("998877665544")
                .inscritoEn(Instant.now().minus(1, ChronoUnit.HOURS))
                .build());
        LocalDate fecha = TestFechas.diaHabilSiguiente();

        mvc.perform(programarComo(sesion, UUID.randomUUID().toString(), cuerpo("B-NUEVO", 400_000, fecha)))
                .andExpect(status().isCreated());

        mvc.perform(programarComo(sesion, UUID.randomUUID().toString(), cuerpo("B-NUEVO", 200_000, fecha)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo").value("TOPE_BENEFICIARIO_NUEVO"));
    }

    private MockHttpServletRequestBuilder programar(String clave, String cuerpo) {
        return programarComo(SESION_DEMO, clave, cuerpo);
    }

    private MockHttpServletRequestBuilder programarComo(String sesion, String clave, String cuerpo) {
        return post("/api/v1/transferencias")
                .header(SesionService.ENCABEZADO, sesion)
                .header("Idempotency-Key", clave)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    private static String cuerpo(String beneficiarioId, long monto, LocalDate fecha) {
        return """
                {"beneficiarioId":"%s","monto":%d,"fechaEjecucion":"%s"}
                """.formatted(beneficiarioId, monto, fecha);
    }
}
