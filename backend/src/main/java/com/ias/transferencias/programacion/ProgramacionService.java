package com.ias.transferencias.programacion;

import com.ias.transferencias.calendario.CalendarioColombia;
import com.ias.transferencias.comun.ApiException;
import com.ias.transferencias.programacion.domain.Beneficiario;
import com.ias.transferencias.programacion.domain.BeneficiarioRepository;
import com.ias.transferencias.programacion.domain.EstadoTransferencia;
import com.ias.transferencias.programacion.domain.Transferencia;
import com.ias.transferencias.programacion.domain.TransferenciaRepository;
import com.ias.transferencias.programacion.dto.BeneficiarioResponse;
import com.ias.transferencias.programacion.dto.ProgramacionResponse;
import com.ias.transferencias.programacion.dto.ProgramarTransferenciaRequest;
import com.ias.transferencias.programacion.dto.ProgramarTransferenciaResponse;
import com.ias.transferencias.programacion.dto.TransferenciaResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static com.ias.transferencias.programacion.ReglasProducto.CUPO_DIARIO;
import static com.ias.transferencias.programacion.ReglasProducto.DIAS_MAXIMOS_PROGRAMACION;
import static com.ias.transferencias.programacion.ReglasProducto.ESTADOS_QUE_CONSUMEN;
import static com.ias.transferencias.programacion.ReglasProducto.TOPE_BENEFICIARIO_NUEVO;
import static com.ias.transferencias.programacion.ReglasProducto.VENTANA_BENEFICIARIO_NUEVO;
import static com.ias.transferencias.programacion.ReglasProducto.ZONA_COLOMBIA;

@Service
@RequiredArgsConstructor
public class ProgramacionService {

    private final BeneficiarioRepository beneficiarios;
    private final TransferenciaRepository transferencias;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ProgramacionResponse consultar(String clienteId, String fechaTexto) {
        LocalDate fecha = parsearFecha(fechaTexto)
                .orElseThrow(() -> ApiException.peticionInvalida("FECHA_INVALIDA", "fecha",
                        "La fecha debe tener formato AAAA-MM-DD."));

        return new ProgramacionResponse(
                fecha,
                CUPO_DIARIO,
                cupoDisponible(clienteId, fecha),
                beneficiarios.findByClienteIdOrderByIdAsc(clienteId).stream()
                        .map(BeneficiarioResponse::desde)
                        .toList(),
                transferencias.findByClienteIdAndFechaEjecucionOrderByCreadaEnAsc(clienteId, fecha).stream()
                        .map(TransferenciaResponse::desde)
                        .toList());
    }

    @Transactional
    public ProgramarTransferenciaResponse programar(String clienteId, String idempotencyKey,
                                                    ProgramarTransferenciaRequest req) {
        // Bloquear los beneficiarios del cliente serializa sus programaciones: dos peticiones
        // simultáneas no pueden leer el mismo cupo al mismo tiempo.
        var beneficiariosDelCliente = beneficiarios.bloquearPorCliente(clienteId);

        String huella = huella(req);
        Optional<Transferencia> previa = transferencias.findByClienteIdAndIdempotencyKey(clienteId, idempotencyKey);
        if (previa.isPresent()) {
            return reintento(clienteId, previa.get(), huella);
        }

        Beneficiario beneficiario = beneficiariosDelCliente.stream()
                .filter(b -> b.getId().equals(req.beneficiarioId()))
                .findFirst()
                .orElseThrow(() -> ApiException.reglaNegocio("BENEFICIARIO_INEXISTENTE", "beneficiarioId",
                        "El beneficiario no está inscrito para este cliente."));

        LocalDate fecha = parsearFecha(req.fechaEjecucion())
                .orElseThrow(() -> ApiException.reglaNegocio("FECHA_INVALIDA", "fechaEjecucion",
                        "La fecha debe tener formato AAAA-MM-DD."));
        validarFecha(fecha);

        long monto = req.monto();
        // H2 guarda microsegundos; truncamos aquí para que el 201 y los reintentos devuelvan lo mismo.
        Instant ahora = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        validarTopeBeneficiarioNuevo(beneficiario, monto, ahora);

        long consumido = transferencias.sumarCupo(clienteId, fecha, ESTADOS_QUE_CONSUMEN);
        if (consumido + monto > CUPO_DIARIO) {
            throw ApiException.reglaNegocio("CUPO_EXCEDIDO", "monto",
                    "Superas el cupo diario. Te quedan " + (CUPO_DIARIO - consumido) + " COP para esa fecha.");
        }

        Transferencia nueva = transferencias.save(Transferencia.builder()
                .id("T-" + UUID.randomUUID().toString().substring(0, 8))
                .clienteId(clienteId)
                .beneficiario(beneficiario)
                .monto(monto)
                .fechaEjecucion(fecha)
                .concepto(conceptoOpcional(req.concepto()))
                .estado(EstadoTransferencia.PROGRAMADA)
                .creadaEn(ahora)
                .idempotencyKey(idempotencyKey)
                .requestHash(huella)
                .build());

        return new ProgramarTransferenciaResponse(
                TransferenciaResponse.desde(nueva),
                CUPO_DIARIO - consumido - monto);
    }

    // Misma clave y mismo cuerpo: devolvemos lo que ya se creó. Misma clave con otro cuerpo: 409.
    private ProgramarTransferenciaResponse reintento(String clienteId, Transferencia previa, String huella) {
        if (!huella.equals(previa.getRequestHash())) {
            throw ApiException.idempotenciaConflicto();
        }
        return new ProgramarTransferenciaResponse(
                TransferenciaResponse.desde(previa),
                cupoDisponible(clienteId, previa.getFechaEjecucion()));
    }

    private void validarFecha(LocalDate fecha) {
        LocalDate hoy = LocalDate.now(clock.withZone(ZONA_COLOMBIA));
        boolean fueraDeRango = fecha.isBefore(hoy.plusDays(1))
                || fecha.isAfter(hoy.plusDays(DIAS_MAXIMOS_PROGRAMACION));
        if (fueraDeRango || !CalendarioColombia.esDiaHabil(fecha)) {
            throw ApiException.reglaNegocio("FECHA_INVALIDA", "fechaEjecucion",
                    "La fecha debe ser un día hábil entre mañana y dentro de 60 días.");
        }
    }

    // La medida aplica a lo que se programe mientras el beneficiario sea recién inscrito (24 h).
    private void validarTopeBeneficiarioNuevo(Beneficiario beneficiario, long monto, Instant ahora) {
        Instant finVentana = beneficiario.getInscritoEn().plus(VENTANA_BENEFICIARIO_NUEVO);
        if (!ahora.isBefore(finVentana)) {
            return;
        }
        long yaProgramado = transferencias.sumarPorBeneficiarioEntre(
                beneficiario.getId(), beneficiario.getInscritoEn(), finVentana, ESTADOS_QUE_CONSUMEN);
        if (yaProgramado + monto > TOPE_BENEFICIARIO_NUEVO) {
            throw ApiException.reglaNegocio("TOPE_BENEFICIARIO_NUEVO", "monto",
                    "Beneficiario recién inscrito: el máximo hacia él es 500.000 COP en sus primeras 24 horas.");
        }
    }

    private long cupoDisponible(String clienteId, LocalDate fecha) {
        return CUPO_DIARIO - transferencias.sumarCupo(clienteId, fecha, ESTADOS_QUE_CONSUMEN);
    }

    private static Optional<LocalDate> parsearFecha(String texto) {
        try {
            return Optional.of(LocalDate.parse(texto));
        } catch (DateTimeParseException | NullPointerException e) {
            return Optional.empty();
        }
    }

    private static String conceptoOpcional(String concepto) {
        return concepto == null || concepto.isBlank() ? null : concepto.trim();
    }

    // Huella del cuerpo para detectar si una Idempotency-Key se reutiliza con datos distintos.
    private static String huella(ProgramarTransferenciaRequest req) {
        String base = String.join("|",
                req.beneficiarioId(),
                String.valueOf(req.monto()),
                req.fechaEjecucion(),
                Objects.toString(conceptoOpcional(req.concepto()), ""));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(base.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
