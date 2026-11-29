package com.gdi.citas.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.gdi.citas.model.Pago;

public interface PagoRepository extends JpaRepository<Pago, Integer> {

    @EntityGraph(attributePaths = {"usuario", "tratamiento"})
    List<Pago> findByPacienteIdOrderByFechaDescIdDesc(Integer pacienteId);

    @EntityGraph(attributePaths = {"paciente", "usuario"})
    List<Pago> findByFechaBetweenOrderByFechaDescIdDesc(LocalDateTime desde, LocalDateTime hasta);

    /** Lo que ya se abonó a un tratamiento (0 si no hay pagos). */
    @Query("select coalesce(sum(p.monto), 0) from Pago p where p.tratamiento.id = :tratamientoId")
    BigDecimal totalPagado(@Param("tratamientoId") Integer tratamientoId);
}
