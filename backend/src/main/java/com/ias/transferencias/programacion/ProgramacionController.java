package com.ias.transferencias.programacion;

import com.ias.transferencias.programacion.dto.ProgramacionResponse;
import com.ias.transferencias.programacion.dto.ProgramarTransferenciaRequest;
import com.ias.transferencias.programacion.dto.ProgramarTransferenciaResponse;
import com.ias.transferencias.sesion.SesionInterceptor;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ProgramacionController {

    private final ProgramacionService programacion;

    @GetMapping("/programacion")
    public ProgramacionResponse consultar(@RequestAttribute(SesionInterceptor.ATRIBUTO_CLIENTE) String clienteId,
                                          @RequestParam("fecha") String fecha) {
        return programacion.consultar(clienteId, fecha);
    }

    @PostMapping("/transferencias")
    @ResponseStatus(HttpStatus.CREATED)
    public ProgramarTransferenciaResponse programar(
            @RequestAttribute(SesionInterceptor.ATRIBUTO_CLIENTE) String clienteId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody ProgramarTransferenciaRequest request) {
        return programacion.programar(clienteId, idempotencyKey, request);
    }
}
