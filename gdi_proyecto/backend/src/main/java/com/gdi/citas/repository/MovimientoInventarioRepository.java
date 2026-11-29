package com.gdi.citas.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.gdi.citas.model.MovimientoInventario;

public interface MovimientoInventarioRepository extends JpaRepository<MovimientoInventario, Integer> {

    @EntityGraph(attributePaths = {"usuario"})
    List<MovimientoInventario> findByMaterialIdOrderByFechaDescIdDesc(Integer materialId);
}
