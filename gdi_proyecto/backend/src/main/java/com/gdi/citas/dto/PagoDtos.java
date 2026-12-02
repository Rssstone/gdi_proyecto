package com.gdi.citas.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.gdi.citas.model.Pago;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Pagos: tratamientos que se cobran, abonos, cuenta del paciente y caja del día. */
public final class PagoDtos {

    private PagoDtos() {
    }

    /** Tratamiento que se le cobra al paciente. Si viene de una cita completada, se manda su id. */
    public record TratamientoRequest(
            @NotBlank(message = "Elige el tratamiento de la lista") @Size(max = 255, message = "Máximo 255 caracteres") String concepto,
            /** Se ignora: el costo sale de la lista de precios (Catalogo). Se deja para compatibilidad. */
            @DecimalMin(value = "1", message = "El costo mínimo es $1") @DecimalMax(value = "1000000", message = "Máximo $1,000,000") BigDecimal costo,
            LocalDate fecha,
            Integer citaId,
            @Size(max = 1000, message = "Máximo 1000 caracteres") String observaciones) {
    }

    /** Abono a un tratamiento. */
    public record PagoRequest(
            @NotNull(message = "Selecciona un paciente") Integer pacienteId,
            @NotNull(message = "Elige el tratamiento que se paga") Integer tratamientoId,
            @NotNull(message = "Indica el monto")
            @DecimalMin(value = "0.01", message = "El monto debe ser mayor a $0") @DecimalMax(value = "1000000", message = "Máximo $1,000,000") BigDecimal monto,
            @NotBlank(message = "Elige la forma de pago")
            @Pattern(regexp = "Efectivo|Tarjeta|Transferencia", message = "Forma de pago no válida") String metodo,
            Integer usuarioId) {
    }

    public record TratamientoResponse(Integer id, LocalDate fecha, String concepto, BigDecimal costo, BigDecimal pagado,
                                      BigDecimal saldo, Integer citaId) {
    }

    public record PagoResponse(Integer id, String folio,
                               @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm") LocalDateTime fecha,
                               Integer pacienteId, String pacienteNombre, Integer tratamientoId, String concepto,
                               BigDecimal monto, BigDecimal saldoPendiente, String metodo, String usuarioNombre) {
        public static PagoResponse de(Pago p) {
            return new PagoResponse(p.getId(), String.format("P-%06d", p.getId()), p.getFecha(), p.getPaciente().getId(),
                    p.getPaciente().getNombreCompleto(), p.getTratamiento() == null ? null : p.getTratamiento().getId(),
                    p.getConcepto(), p.getMonto(), p.getSaldoPendiente(), p.getMetodo(),
                    p.getUsuario() == null ? null : p.getUsuario().getNombreCompleto());
        }
    }

    /** Estado de cuenta: lo que se le ha cobrado, lo que ha pagado y lo que debe. */
    public record CuentaResponse(Integer pacienteId, String pacienteNombre, String telefono, BigDecimal totalCargos,
                                 BigDecimal totalPagado, BigDecimal saldo, List<TratamientoResponse> tratamientos,
                                 List<PagoResponse> pagos) {
    }

    /** Paciente que todavía debe algo. */
    public record SaldoPaciente(Integer pacienteId, String pacienteNombre, String telefono, BigDecimal saldo,
                                int tratamientosConSaldo) {
    }

    /** Caja: lo cobrado en un rango de fechas, total y por forma de pago. */
    public record CajaResponse(LocalDate desde, LocalDate hasta, BigDecimal total, Map<String, BigDecimal> porMetodo,
                               List<PagoResponse> pagos) {
    }
}
