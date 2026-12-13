package com.ias.transferencias.sesion;

import com.ias.transferencias.comun.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SesionServiceTest {

    private final RelojManual reloj = new RelojManual(Instant.parse("2026-12-13T15:00:00Z"));
    private final SesionService sesiones = new SesionService(reloj);

    @Test
    void expiraTrasCincoMinutosSinActividadPeroCualquierPeticionLaRenueva() {
        sesiones.iniciar("sesion-1", "CLI-000731");

        reloj.avanzar(Duration.ofMinutes(4));
        assertThat(sesiones.clienteAutenticado("sesion-1")).isEqualTo("CLI-000731");

        reloj.avanzar(Duration.ofMinutes(4));
        assertThat(sesiones.clienteAutenticado("sesion-1")).isEqualTo("CLI-000731");

        reloj.avanzar(Duration.ofMinutes(5).plusSeconds(1));
        assertThatThrownBy(() -> sesiones.clienteAutenticado("sesion-1"))
                .isInstanceOf(ApiException.class)
                .extracting("status").isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void rechazaSesionAusenteODesconocida() {
        assertThatThrownBy(() -> sesiones.clienteAutenticado(null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> sesiones.clienteAutenticado("no-existe")).isInstanceOf(ApiException.class);
    }

    // Reloj que avanza a mano para probar la expiración sin esperar cinco minutos reales.
    private static final class RelojManual extends Clock {

        private Instant instante;

        private RelojManual(Instant instante) {
            this.instante = instante;
        }

        void avanzar(Duration duracion) {
            instante = instante.plus(duracion);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instante;
        }
    }
}
