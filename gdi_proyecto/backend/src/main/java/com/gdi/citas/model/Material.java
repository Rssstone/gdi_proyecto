package com.gdi.citas.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Material o insumo de la clínica (guantes, resina, anestesia…) con su existencia y el mínimo para reponer (RF-10). */
@Entity
@Table(name = "inventario")
public class Material {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "nombre_producto", nullable = false, length = 150)
    private String nombre;

    /** Cómo se cuenta: pieza, caja, cartucho, jeringa… */
    @Column(length = 30)
    private String unidad;

    @Column(name = "cantidad_actual", nullable = false)
    private int cantidadActual;

    @Column(name = "nivel_minimo", nullable = false)
    private int nivelMinimo;

    @Column(name = "fecha_ultima_actualizacion")
    private LocalDateTime actualizado;

    /** Stock bajo: la existencia ya llegó al mínimo y hay que reponer. */
    public boolean bajoStock() {
        return cantidadActual <= nivelMinimo;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getUnidad() { return unidad; }
    public void setUnidad(String unidad) { this.unidad = unidad; }
    public int getCantidadActual() { return cantidadActual; }
    public void setCantidadActual(int cantidadActual) { this.cantidadActual = cantidadActual; }
    public int getNivelMinimo() { return nivelMinimo; }
    public void setNivelMinimo(int nivelMinimo) { this.nivelMinimo = nivelMinimo; }
    public LocalDateTime getActualizado() { return actualizado; }
    public void setActualizado(LocalDateTime actualizado) { this.actualizado = actualizado; }
}
