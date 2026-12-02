package com.gdi.citas.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gdi.citas.config.Bitacora;
import com.gdi.citas.config.Catalogo;
import com.gdi.citas.dto.PagoDtos.CajaResponse;
import com.gdi.citas.dto.PagoDtos.CuentaResponse;
import com.gdi.citas.dto.PagoDtos.PagoRequest;
import com.gdi.citas.dto.PagoDtos.PagoResponse;
import com.gdi.citas.dto.PagoDtos.SaldoPaciente;
import com.gdi.citas.dto.PagoDtos.TratamientoRequest;
import com.gdi.citas.dto.PagoDtos.TratamientoResponse;
import com.gdi.citas.exception.RecursoNoEncontradoException;
import com.gdi.citas.exception.ReglaNegocioException;
import com.gdi.citas.model.Cita;
import com.gdi.citas.model.EstadoCita;
import com.gdi.citas.model.Expediente;
import com.gdi.citas.model.Paciente;
import com.gdi.citas.model.Pago;
import com.gdi.citas.model.Tratamiento;
import com.gdi.citas.repository.CitaRepository;
import com.gdi.citas.repository.ExpedienteRepository;
import com.gdi.citas.repository.PacienteRepository;
import com.gdi.citas.repository.PagoRepository;
import com.gdi.citas.repository.TratamientoRepository;
import com.gdi.citas.repository.UsuarioRepository;

/**
 * Pagos de los pacientes. Reglas:
 * - Lo que se cobra es un tratamiento con su costo; los pagos son abonos a ese tratamiento.
 * - No se puede pagar más de lo que se debe del tratamiento, ni montos de $0.
 * - El tratamiento debe ser del mismo paciente que paga.
 * - Si el cobro viene de una cita, la cita debe ser del paciente, estar completada y no tener ya un cobro.
 * - Saldo del paciente = suma de costos - suma de pagos.
 * - El tratamiento se elige de la lista de precios de la clínica (Catalogo): el costo no lo escribe la recepción.
 */
@Service
public class PagoService {

    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);

    private final PacienteRepository pacienteRepository;
    private final ExpedienteRepository expedienteRepository;
    private final TratamientoRepository tratamientoRepository;
    private final PagoRepository pagoRepository;
    private final CitaRepository citaRepository;
    private final UsuarioRepository usuarioRepository;
    private final Catalogo catalogo;
    private final Clock clock;

    public PagoService(PacienteRepository pacienteRepository, ExpedienteRepository expedienteRepository,
                       TratamientoRepository tratamientoRepository, PagoRepository pagoRepository,
                       CitaRepository citaRepository, UsuarioRepository usuarioRepository, Catalogo catalogo, Clock clock) {
        this.pacienteRepository = pacienteRepository;
        this.expedienteRepository = expedienteRepository;
        this.tratamientoRepository = tratamientoRepository;
        this.pagoRepository = pagoRepository;
        this.citaRepository = citaRepository;
        this.usuarioRepository = usuarioRepository;
        this.catalogo = catalogo;
        this.clock = clock;
    }

    /** Estado de cuenta del paciente: tratamientos con lo pagado y lo que falta, y su historial de pagos. */
    @Transactional(readOnly = true)
    public CuentaResponse cuenta(Integer pacienteId) {
        Paciente p = buscarPaciente(pacienteId);
        List<TratamientoResponse> tratamientos = tratamientoRepository.findByExpedientePacienteIdOrderByFechaAscIdAsc(pacienteId)
                .stream().map(this::aRespuesta).toList();
        BigDecimal cargos = tratamientos.stream().map(TratamientoResponse::costo).reduce(CERO, BigDecimal::add);
        BigDecimal pagado = tratamientos.stream().map(TratamientoResponse::pagado).reduce(CERO, BigDecimal::add);
        List<PagoResponse> pagos = pagoRepository.findByPacienteIdOrderByFechaDescIdDesc(pacienteId).stream()
                .map(PagoResponse::de).toList();
        return new CuentaResponse(p.getId(), p.getNombreCompleto(), p.getTelefono(), cargos, pagado,
                cargos.subtract(pagado), tratamientos, pagos);
    }

    @Transactional
    public TratamientoResponse agregarTratamiento(Integer pacienteId, TratamientoRequest req) {
        Paciente p = buscarPaciente(pacienteId);
        Catalogo.TratamientoCatalogo precio = catalogo.tratamiento(req.concepto()).orElseThrow(() -> new ReglaNegocioException(
                "Elige el tratamiento de la lista de precios; «" + req.concepto() + "» no está en la lista."));
        LocalDate hoy = LocalDate.now(clock);
        LocalDate fecha = req.fecha() == null ? hoy : req.fecha();
        if (fecha.isAfter(hoy)) {
            throw new ReglaNegocioException("La fecha del tratamiento no puede ser futura.");
        }
        Cita cita = null;
        if (req.citaId() != null) {
            cita = citaRepository.findById(req.citaId())
                    .orElseThrow(() -> new RecursoNoEncontradoException("Cita no encontrada: " + req.citaId()));
            if (!cita.getPaciente().getId().equals(pacienteId)) {
                throw new ReglaNegocioException("La cita #" + cita.getId() + " no es de " + p.getNombreCompleto() + ".");
            }
            if (cita.getEstado() != EstadoCita.Completada) {
                throw new ReglaNegocioException("Solo se cobran citas completadas (esta cita está " + cita.getEstado() + ").");
            }
            if (tratamientoRepository.existsByCitaId(cita.getId())) {
                throw ReglaNegocioException.conflicto("La cita #" + cita.getId() + " ya tiene su cobro registrado.");
            }
        }
        Tratamiento t = new Tratamiento();
        t.setExpediente(expedienteDe(p));
        t.setCita(cita);
        t.setFecha(fecha);
        t.setConcepto(precio.concepto());
        t.setCosto(precio.precio());
        t.setObservaciones(req.observaciones() == null || req.observaciones().isBlank() ? null : req.observaciones().trim());
        tratamientoRepository.save(t);
        Bitacora.anotar("Tratamiento #{} por cobrar a {}: {} · ${}", t.getId(), p.getNombreCompleto(), t.getConcepto(), t.getCosto());
        return aRespuesta(t);
    }

    @Transactional
    public PagoResponse registrarPago(PagoRequest req) {
        Paciente p = buscarPaciente(req.pacienteId());
        Tratamiento t = tratamientoRepository.findById(req.tratamientoId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Tratamiento no encontrado: " + req.tratamientoId()));
        if (!t.getExpediente().getPaciente().getId().equals(p.getId())) {
            throw new ReglaNegocioException("Ese tratamiento no es de " + p.getNombreCompleto() + ".");
        }
        BigDecimal monto = req.monto().setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal saldo = t.getCosto().subtract(pagoRepository.totalPagado(t.getId()));
        if (saldo.signum() <= 0) {
            throw new ReglaNegocioException("«" + t.getConcepto() + "» ya está pagado por completo.");
        }
        if (monto.compareTo(saldo) > 0) {
            throw new ReglaNegocioException("El saldo de «" + t.getConcepto() + "» es $" + saldo
                    + "; no se puede cobrar $" + monto + ".");
        }
        Pago pago = new Pago();
        pago.setPaciente(p);
        pago.setTratamiento(t);
        pago.setMonto(monto);
        pago.setSaldoPendiente(saldo.subtract(monto));
        pago.setConcepto(t.getConcepto());
        pago.setMetodo(req.metodo());
        pago.setUsuario(req.usuarioId() == null ? null : usuarioRepository.findById(req.usuarioId()).orElse(null));
        pago.setFecha(LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES));
        pagoRepository.save(pago);
        Bitacora.anotar("Pago {} de {}: ${} en {} por «{}» · saldo restante ${}", String.format("P-%06d", pago.getId()),
                p.getNombreCompleto(), monto, req.metodo(), t.getConcepto(), pago.getSaldoPendiente());
        return PagoResponse.de(pago);
    }

    /** Pacientes que todavía deben algo, del saldo más alto al más bajo. */
    @Transactional(readOnly = true)
    public List<SaldoPaciente> saldosPendientes() {
        List<SaldoPaciente> lista = new ArrayList<>();
        for (Paciente p : pacienteRepository.findAll()) {
            List<TratamientoResponse> ts = tratamientoRepository.findByExpedientePacienteIdOrderByFechaAscIdAsc(p.getId())
                    .stream().map(this::aRespuesta).toList();
            BigDecimal saldo = ts.stream().map(TratamientoResponse::saldo).reduce(CERO, BigDecimal::add);
            if (saldo.signum() > 0) {
                lista.add(new SaldoPaciente(p.getId(), p.getNombreCompleto(), p.getTelefono(), saldo,
                        (int) ts.stream().filter(t -> t.saldo().signum() > 0).count()));
            }
        }
        lista.sort(Comparator.comparing(SaldoPaciente::saldo).reversed());
        return lista;
    }

    /** Caja: lo cobrado entre dos fechas, total y por forma de pago. */
    @Transactional(readOnly = true)
    public CajaResponse caja(LocalDate desde, LocalDate hasta) {
        LocalDate hoy = LocalDate.now(clock);
        LocalDate d = desde == null ? hoy : desde;
        LocalDate h = hasta == null ? d : hasta;
        if (h.isBefore(d)) {
            throw new ReglaNegocioException("La fecha final no puede ser anterior a la inicial.");
        }
        List<PagoResponse> pagos = pagoRepository.findByFechaBetweenOrderByFechaDescIdDesc(d.atStartOfDay(),
                h.plusDays(1).atStartOfDay().minusNanos(1)).stream().map(PagoResponse::de).toList();
        Map<String, BigDecimal> porMetodo = new LinkedHashMap<>();
        for (String m : List.of("Efectivo", "Tarjeta", "Transferencia")) porMetodo.put(m, CERO);
        pagos.forEach(pg -> porMetodo.merge(pg.metodo() == null ? "Efectivo" : pg.metodo(), pg.monto(), BigDecimal::add));
        BigDecimal total = pagos.stream().map(PagoResponse::monto).reduce(CERO, BigDecimal::add);
        return new CajaResponse(d, h, total, porMetodo, pagos);
    }

    private TratamientoResponse aRespuesta(Tratamiento t) {
        BigDecimal costo = t.getCosto() == null ? CERO : t.getCosto();
        BigDecimal pagado = pagoRepository.totalPagado(t.getId()).setScale(2, java.math.RoundingMode.HALF_UP);
        return new TratamientoResponse(t.getId(), t.getFecha(), t.getConcepto(), costo, pagado, costo.subtract(pagado),
                t.getCita() == null ? null : t.getCita().getId());
    }

    private Expediente expedienteDe(Paciente paciente) {
        return expedienteRepository.findFirstByPacienteIdOrderByIdAsc(paciente.getId()).orElseGet(() -> {
            Expediente nuevo = new Expediente();
            nuevo.setPaciente(paciente);
            return expedienteRepository.save(nuevo);
        });
    }

    private Paciente buscarPaciente(Integer id) {
        return pacienteRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Paciente no encontrado: " + id));
    }
}
