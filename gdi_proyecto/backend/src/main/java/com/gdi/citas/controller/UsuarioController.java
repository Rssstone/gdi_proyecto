package com.gdi.citas.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gdi.citas.config.Sesiones;
import com.gdi.citas.dto.UsuarioDtos.LoginRequest;
import com.gdi.citas.dto.UsuarioDtos.LoginResponse;
import com.gdi.citas.dto.UsuarioDtos.UsuarioResponse;
import com.gdi.citas.service.UsuarioService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class UsuarioController {

    private final UsuarioService usuarioService;
    private final Sesiones sesiones;

    public UsuarioController(UsuarioService usuarioService, Sesiones sesiones) {
        this.usuarioService = usuarioService;
        this.sesiones = sesiones;
    }

    /** Inicio de sesión: si el correo y la contraseña coinciden, regresa el usuario y su token. */
    @PostMapping("/auth/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        return usuarioService.login(req);
    }

    /** Cierra la sesión: el token deja de servir. */
    @PostMapping("/auth/salir")
    public ResponseEntity<Void> salir(@RequestHeader(value = "Authorization", required = false) String autorizacion) {
        sesiones.cerrar(autorizacion != null && autorizacion.startsWith("Bearer ") ? autorizacion.substring(7) : null);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/usuarios/odontologos")
    public List<UsuarioResponse> odontologos() {
        return usuarioService.odontologos();
    }
}
