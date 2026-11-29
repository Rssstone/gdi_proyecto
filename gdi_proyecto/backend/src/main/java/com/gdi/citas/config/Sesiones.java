package com.gdi.citas.config;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.gdi.citas.model.Rol;
import com.gdi.citas.model.Usuario;

/**
 * Sesiones abiertas: al iniciar sesión se entrega un token aleatorio y cada petición a la API lo manda en el encabezado
 * {@code Authorization: Bearer <token>}. El token dura 12 horas. Se guarda en memoria: si el backend se reinicia,
 * el personal vuelve a iniciar sesión.
 */
@Component
public class Sesiones {

    public static final String ATRIBUTO = "gdi.sesion";
    private static final Duration DURACION = Duration.ofHours(12);
    private static final SecureRandom AZAR = new SecureRandom();

    /** Quién está detrás de una petición. */
    public record Sesion(Integer usuarioId, String nombre, Rol rol, Instant expira) {
    }

    private final Map<String, Sesion> abiertas = new ConcurrentHashMap<>();
    private final Clock clock;

    public Sesiones(Clock clock) {
        this.clock = clock;
    }

    public String abrir(Usuario u) {
        byte[] bytes = new byte[32];
        AZAR.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        abiertas.put(token, new Sesion(u.getId(), u.getNombreCompleto(), u.getRol(), clock.instant().plus(DURACION)));
        return token;
    }

    public Optional<Sesion> validar(String token) {
        if (token == null || token.isBlank()) return Optional.empty();
        Sesion s = abiertas.get(token);
        if (s == null) return Optional.empty();
        if (clock.instant().isAfter(s.expira())) {
            abiertas.remove(token);
            return Optional.empty();
        }
        return Optional.of(s);
    }

    public void cerrar(String token) {
        if (token != null) abiertas.remove(token);
    }
}
