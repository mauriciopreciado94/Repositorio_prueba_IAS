package com.ias.transferencias.comun;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ManejadorErrores {

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> manejarApiException(ApiException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(new ApiError(ex.getCodigo(), ex.getCampo(), ex.getMessage()));
    }

    // Las validaciones del cuerpo responden 422 con el código de negocio del campo, como pide el contrato.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> manejarValidacion(MethodArgumentNotValidException ex) {
        FieldError error = ex.getBindingResult().getFieldErrors().get(0);
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(new ApiError(codigoDeCampo(error.getField()), error.getField(), error.getDefaultMessage()));
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiError> manejarEncabezadoFaltante(MissingRequestHeaderException ex) {
        return ResponseEntity.badRequest()
                .body(new ApiError("ENCABEZADO_REQUERIDO", ex.getHeaderName(), "Falta el encabezado " + ex.getHeaderName() + "."));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> manejarCuerpoInvalido(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest()
                .body(new ApiError("PETICION_INVALIDA", null, "El cuerpo de la petición no es válido."));
    }

    private static String codigoDeCampo(String campo) {
        return switch (campo) {
            case "beneficiarioId" -> "BENEFICIARIO_INEXISTENTE";
            case "monto" -> "MONTO_INVALIDO";
            case "fechaEjecucion" -> "FECHA_INVALIDA";
            case "concepto" -> "CONCEPTO_INVALIDO";
            default -> "PETICION_INVALIDA";
        };
    }
}
