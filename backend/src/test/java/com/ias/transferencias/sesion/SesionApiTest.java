package com.ias.transferencias.sesion;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SesionApiTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void creaUnaSesionNuevaQueSiRecibeLaApi() throws Exception {
        String respuesta = mvc.perform(post("/api/v1/sesion"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String sesionId = JsonPath.read(respuesta, "$.sesionId");

        mvc.perform(get("/api/v1/programacion").param("fecha", "2026-12-15")
                        .header(SesionService.ENCABEZADO, sesionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fecha").value("2026-12-15"));
    }
}
