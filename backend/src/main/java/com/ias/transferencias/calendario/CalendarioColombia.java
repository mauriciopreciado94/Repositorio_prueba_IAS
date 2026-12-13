package com.ias.transferencias.calendario;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.HashSet;
import java.util.Set;

/**
 * Festivos de Colombia calculados por año (Ley Emiliani y Pascua).
 * Así no hay que mantener una tabla por año.
 */
public final class CalendarioColombia {

    private CalendarioColombia() {
    }

    public static boolean esDiaHabil(LocalDate fecha) {
        DayOfWeek dia = fecha.getDayOfWeek();
        return dia != DayOfWeek.SATURDAY && dia != DayOfWeek.SUNDAY && !esFestivo(fecha);
    }

    public static boolean esFestivo(LocalDate fecha) {
        return festivos(fecha.getYear()).contains(fecha);
    }

    public static Set<LocalDate> festivos(int anio) {
        LocalDate pascua = pascua(anio);
        Set<LocalDate> festivos = new HashSet<>();

        // Fechas fijas
        festivos.add(LocalDate.of(anio, 1, 1));
        festivos.add(LocalDate.of(anio, 5, 1));
        festivos.add(LocalDate.of(anio, 7, 20));
        festivos.add(LocalDate.of(anio, 8, 7));
        festivos.add(LocalDate.of(anio, 12, 8));
        festivos.add(LocalDate.of(anio, 12, 25));

        // Se corren al lunes siguiente si no caen en lunes
        int[][] movibles = {{1, 6}, {3, 19}, {6, 29}, {8, 15}, {10, 12}, {11, 1}, {11, 11}};
        for (int[] mes : movibles) {
            festivos.add(siguienteLunes(LocalDate.of(anio, mes[0], mes[1])));
        }

        // Ligados a la Pascua
        festivos.add(pascua.minusDays(3));                  // Jueves santo
        festivos.add(pascua.minusDays(2));                  // Viernes santo
        festivos.add(siguienteLunes(pascua.plusDays(39)));  // Ascensión
        festivos.add(siguienteLunes(pascua.plusDays(60)));  // Corpus Christi
        festivos.add(siguienteLunes(pascua.plusDays(68)));  // Sagrado Corazón
        return festivos;
    }

    /** Algoritmo anónimo gregoriano (Meeus/Jones/Butcher). */
    static LocalDate pascua(int anio) {
        int a = anio % 19;
        int b = anio / 100;
        int c = anio % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int mes = (h + l - 7 * m + 114) / 31;
        int dia = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(anio, mes, dia);
    }

    private static LocalDate siguienteLunes(LocalDate fecha) {
        return fecha.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
    }
}
