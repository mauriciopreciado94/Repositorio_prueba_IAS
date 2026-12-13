package com.ias.transferencias;

import com.ias.transferencias.calendario.CalendarioColombia;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static com.ias.transferencias.programacion.ReglasProducto.ZONA_COLOMBIA;

public final class TestFechas {

    private TestFechas() {
    }

    public static LocalDate diaHabilSiguiente() {
        LocalDate dia = LocalDate.now(ZONA_COLOMBIA).plusDays(1);
        while (!CalendarioColombia.esDiaHabil(dia)) {
            dia = dia.plusDays(1);
        }
        return dia;
    }

    public static List<LocalDate> diasHabiles(int dias) {
        List<LocalDate> habiles = new ArrayList<>();
        LocalDate hoy = LocalDate.now(ZONA_COLOMBIA);
        for (int i = 1; i <= dias; i++) {
            LocalDate dia = hoy.plusDays(i);
            if (CalendarioColombia.esDiaHabil(dia)) {
                habiles.add(dia);
            }
        }
        return habiles;
    }
}
