package com.ias.transferencias.sesion;

import com.ias.transferencias.datos.DatosEjemploCargador;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Simula el inicio de sesión de CLI-000731. La autenticación real queda fuera del corte.
 */
@RestController
@RequiredArgsConstructor
public class SesionController {

    private final SesionService sesiones;

    @PostMapping("/api/v1/sesion")
    @ResponseStatus(HttpStatus.CREATED)
    public SesionResponse iniciar() {
        String sesionId = "sesion-" + UUID.randomUUID();
        sesiones.iniciar(sesionId, DatosEjemploCargador.CLIENTE_DEMO);
        return new SesionResponse(sesionId);
    }
}
