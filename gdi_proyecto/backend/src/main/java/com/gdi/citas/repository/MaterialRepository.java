package com.gdi.citas.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gdi.citas.model.Material;

public interface MaterialRepository extends JpaRepository<Material, Integer> {

    List<Material> findAllByOrderByNombreAsc();

    Optional<Material> findFirstByNombreIgnoreCase(String nombre);
}
