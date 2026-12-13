package com.ias.transferencias.comun;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/**
 * Error de negocio o de API. El manejador global lo convierte en {@link ApiError}.
 */
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String codigo;
    private final String campo;

    private ApiException(HttpStatus status, String codigo, String campo, String mensaje) {
        super(mensaje);
        this.status = status;
        this.codigo = codigo;
        this.campo = campo;
    }

    public static ApiException reglaNegocio(String codigo, String campo, String mensaje) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, codigo, campo, mensaje);
    }

    public static ApiException peticionInvalida(String codigo, String campo, String mensaje) {
        return new ApiException(HttpStatus.BAD_REQUEST, codigo, campo, mensaje);
    }

    public static ApiException sesionInvalida() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "SESION_INVALIDA", null,
                "La sesión no existe o expiró por inactividad.");
    }

    public static ApiException idempotenciaConflicto() {
        return new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCIA_CONFLICTO", "Idempotency-Key",
                "Esa Idempotency-Key ya se usó con otros datos.");
    }
}
