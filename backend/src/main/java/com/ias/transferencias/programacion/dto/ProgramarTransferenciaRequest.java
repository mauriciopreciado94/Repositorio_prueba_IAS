package com.ias.transferencias.programacion.dto;

import com.ias.transferencias.programacion.ReglasProducto;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ProgramarTransferenciaRequest(
        @NotBlank(message = "Elige un beneficiario inscrito.") String beneficiarioId,
        @NotNull(message = "Escribe el monto.")
        @Min(value = ReglasProducto.MONTO_MINIMO, message = "El monto mínimo es 10.000 COP.") Long monto,
        @NotBlank(message = "Elige una fecha de ejecución.") String fechaEjecucion,
        @Size(max = ReglasProducto.LARGO_MAXIMO_CONCEPTO, message = "El concepto no puede pasar de 40 caracteres.") String concepto
) {
}
