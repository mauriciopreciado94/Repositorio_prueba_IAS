package com.ias.transferencias.sesion;

import com.ias.transferencias.comun.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sesión simulada: el banco la manejará en otro sistema. Aquí solo basta
 * con expirarla tras 5 minutos sin actividad, como pide el glosario.
 */
@Service
@RequiredArgsConstructor
public class SesionService {

    public static final String ENCABEZADO = "X-Session-Id";
    static final Duration INACTIVIDAD_MAXIMA = Duration.ofMinutes(5);

    private final Clock clock;
    private final Map<String, Sesion> sesiones = new ConcurrentHashMap<>();

    public void iniciar(String sesionId, String clienteId) {
        sesiones.put(sesionId, new Sesion(clienteId, clock.instant()));
    }

    public String clienteAutenticado(String sesionId) {
        Sesion sesion = sesionId == null ? null : sesiones.get(sesionId);
        Instant ahora = clock.instant();
        if (sesion == null || Duration.between(sesion.ultimaActividad, ahora).compareTo(INACTIVIDAD_MAXIMA) > 0) {
            if (sesionId != null) {
                sesiones.remove(sesionId);
            }
            throw ApiException.sesionInvalida();
        }
        sesion.ultimaActividad = ahora;
        return sesion.clienteId;
    }

    private static final class Sesion {
        private final String clienteId;
        private volatile Instant ultimaActividad;

        private Sesion(String clienteId, Instant ultimaActividad) {
            this.clienteId = clienteId;
            this.ultimaActividad = ultimaActividad;
        }
    }
}
