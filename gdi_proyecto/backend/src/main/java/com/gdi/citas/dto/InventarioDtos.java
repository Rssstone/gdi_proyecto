package com.gdi.citas.dto;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.gdi.citas.model.Material;
import com.gdi.citas.model.MovimientoInventario;
import com.gdi.citas.model.TipoMovimiento;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Inventario de materiales (RF-10): lo que llega del frontend y lo que se le regresa. */
public final class InventarioDtos {

    private InventarioDtos() {
    }

    /** Alta o edición de un material. La cantidad inicial solo se usa al darlo de alta. */
    public record MaterialRequest(
            @NotBlank(message = "Escribe el nombre del material") @Size(max = 150, message = "Máximo 150 caracteres") String nombre,
            @Size(max = 30, message = "Máximo 30 caracteres") String unidad,
            @Min(value = 0, message = "La existencia no puede ser negativa") @Max(value = 100000, message = "Máximo 100,000") Integer cantidadInicial,
            @NotNull(message = "Indica el mínimo para reponer")
            @Min(value = 0, message = "El mínimo no puede ser negativo") @Max(value = 100000, message = "Máximo 100,000") Integer nivelMinimo) {
    }

    /** Entrada (llega material) o salida (se usa o se desecha). */
    public record MovimientoRequest(
            @NotNull(message = "Indica si es entrada o salida") TipoMovimiento tipo,
            @NotNull(message = "Indica la cantidad")
            @Min(value = 1, message = "La cantidad mínima es 1") @Max(value = 10000, message = "Máximo 10,000 por movimiento") Integer cantidad,
            @Size(max = 255, message = "Máximo 255 caracteres") String nota,
            Integer usuarioId) {
    }

    public record MaterialResponse(Integer id, String nombre, String unidad, int cantidadActual, int nivelMinimo,
                                   boolean bajoStock,
                                   @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm") LocalDateTime actualizado) {
        public static MaterialResponse de(Material m) {
            return new MaterialResponse(m.getId(), m.getNombre(), m.getUnidad(), m.getCantidadActual(), m.getNivelMinimo(),
                    m.bajoStock(), m.getActualizado());
        }
    }

    public record MovimientoResponse(Integer id, TipoMovimiento tipo, int cantidad, Integer existenciaDespues, String nota,
                                     String usuarioNombre,
                                     @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm") LocalDateTime fecha) {
        public static MovimientoResponse de(MovimientoInventario m) {
            return new MovimientoResponse(m.getId(), m.getTipo(), m.getCantidad(), m.getExistenciaDespues(), m.getNota(),
                    m.getUsuario() == null ? null : m.getUsuario().getNombreCompleto(), m.getFecha());
        }
    }
}
