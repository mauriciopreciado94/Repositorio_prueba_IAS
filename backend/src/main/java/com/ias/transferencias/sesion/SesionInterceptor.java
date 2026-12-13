package com.ias.transferencias.sesion;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Valida la sesión antes de llegar al controlador, así un 401 gana a cualquier otro error.
 */
@Component
@RequiredArgsConstructor
public class SesionInterceptor implements HandlerInterceptor {

    public static final String ATRIBUTO_CLIENTE = "clienteId";

    private final SesionService sesiones;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String clienteId = sesiones.clienteAutenticado(request.getHeader(SesionService.ENCABEZADO));
        request.setAttribute(ATRIBUTO_CLIENTE, clienteId);
        return true;
    }
}
