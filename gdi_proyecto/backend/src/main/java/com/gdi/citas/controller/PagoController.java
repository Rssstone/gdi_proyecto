package com.gdi.citas.controller;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.gdi.citas.dto.PagoDtos.CajaResponse;
import com.gdi.citas.dto.PagoDtos.CuentaResponse;
import com.gdi.citas.dto.PagoDtos.PagoRequest;
import com.gdi.citas.dto.PagoDtos.PagoResponse;
import com.gdi.citas.dto.PagoDtos.SaldoPaciente;
import com.gdi.citas.dto.PagoDtos.TratamientoRequest;
import com.gdi.citas.dto.PagoDtos.TratamientoResponse;
import com.gdi.citas.service.PagoService;

import jakarta.validation.Valid;

/** Pagos: estado de cuenta del paciente, tratamientos por cobrar, abonos, saldos y caja. */
@RestController
@RequestMapping("/api")
public class PagoController {

    private final PagoService pagoService;

    public PagoController(PagoService pagoService) {
        this.pagoService = pagoService;
    }

    @GetMapping("/pacientes/{pacienteId}/cuenta")
    public CuentaResponse cuenta(@PathVariable Integer pacienteId) {
        return pagoService.cuenta(pacienteId);
    }

    @PostMapping("/pacientes/{pacienteId}/tratamientos")
    public ResponseEntity<TratamientoResponse> agregarTratamiento(@PathVariable Integer pacienteId,
                                                                  @Valid @RequestBody TratamientoRequest req) {
        TratamientoResponse t = pagoService.agregarTratamiento(pacienteId, req);
        return ResponseEntity.created(URI.create("/api/pacientes/" + pacienteId + "/cuenta")).body(t);
    }

    @PostMapping("/pagos")
    public ResponseEntity<PagoResponse> pagar(@Valid @RequestBody PagoRequest req) {
        PagoResponse p = pagoService.registrarPago(req);
        return ResponseEntity.created(URI.create("/api/pacientes/" + req.pacienteId() + "/cuenta")).body(p);
    }

    @GetMapping("/pagos/saldos")
    public List<SaldoPaciente> saldos() {
        return pagoService.saldosPendientes();
    }

    @GetMapping("/pagos/caja")
    public CajaResponse caja(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return pagoService.caja(desde, hasta);
    }
}
