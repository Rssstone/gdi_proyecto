package com.gdi.citas.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gdi.citas.model.Tratamiento;

public interface TratamientoRepository extends JpaRepository<Tratamiento, Integer> {

    List<Tratamiento> findByExpedientePacienteIdOrderByFechaAscIdAsc(Integer pacienteId);

    boolean existsByCitaId(Integer citaId);
}
