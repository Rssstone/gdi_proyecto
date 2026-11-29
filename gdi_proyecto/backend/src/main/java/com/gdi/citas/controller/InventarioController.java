package com.gdi.citas.controller;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.gdi.citas.dto.InventarioDtos.MaterialRequest;
import com.gdi.citas.dto.InventarioDtos.MaterialResponse;
import com.gdi.citas.dto.InventarioDtos.MovimientoRequest;
import com.gdi.citas.dto.InventarioDtos.MovimientoResponse;
import com.gdi.citas.service.InventarioService;

import jakarta.validation.Valid;

/** Inventario de materiales: existencias, entradas, salidas y alertas de stock bajo (RF-10). */
@RestController
@RequestMapping("/api/inventario")
public class InventarioController {

    private final InventarioService inventarioService;

    public InventarioController(InventarioService inventarioService) {
        this.inventarioService = inventarioService;
    }

    @GetMapping
    public List<MaterialResponse> listar(@RequestParam(required = false) String q,
                                         @RequestParam(defaultValue = "false") boolean soloBajos) {
        return inventarioService.listar(q, soloBajos);
    }

    @PostMapping
    public ResponseEntity<MaterialResponse> crear(@Valid @RequestBody MaterialRequest req) {
        MaterialResponse creado = inventarioService.crear(req);
        return ResponseEntity.created(URI.create("/api/inventario/" + creado.id())).body(creado);
    }

    @PutMapping("/{id}")
    public MaterialResponse actualizar(@PathVariable Integer id, @Valid @RequestBody MaterialRequest req) {
        return inventarioService.actualizar(id, req);
    }

    @PostMapping("/{id}/movimientos")
    public MaterialResponse movimiento(@PathVariable Integer id, @Valid @RequestBody MovimientoRequest req) {
        return inventarioService.registrarMovimiento(id, req);
    }

    @GetMapping("/{id}/movimientos")
    public List<MovimientoResponse> movimientos(@PathVariable Integer id) {
        return inventarioService.movimientos(id);
    }
}
