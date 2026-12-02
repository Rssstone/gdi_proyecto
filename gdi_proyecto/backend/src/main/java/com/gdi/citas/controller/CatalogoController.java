package com.gdi.citas.controller;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gdi.citas.config.Catalogo;

/** Listas cerradas para los formularios: materiales, tratamientos con precio y motivos de entrada/salida. */
@RestController
@RequestMapping("/api/catalogos")
public class CatalogoController {

    @GetMapping
    public Map<String, Object> catalogos() {
        return Map.of("materiales", Catalogo.MATERIALES, "tratamientos", Catalogo.TRATAMIENTOS,
                "motivosEntrada", Catalogo.MOTIVOS_ENTRADA, "motivosSalida", Catalogo.MOTIVOS_SALIDA);
    }
}
