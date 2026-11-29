package com.gdi.citas.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.gdi.citas.config.Sesiones.Sesion;
import com.gdi.citas.model.Rol;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Seguridad de la API:
 * 1. Toda petición a /api necesita una sesión válida (token del inicio de sesión), salvo el login y el horario de la clínica.
 * 2. Además, cada rol solo puede usar sus funciones (RF-12): por ejemplo, recepción no abre expedientes y el odontólogo
 *    no registra cobros. Si no tiene permiso, responde 403.
 */
@Component
@Order(2)
public class FiltroSesion extends OncePerRequestFilter {

    private static final Set<Rol> RECEPCION = Set.of(Rol.Recepcionista, Rol.Administrador);
    private static final Set<Rol> CLINICO = Set.of(Rol.Odontologo, Rol.Administrador);
    private static final Set<Rol> ADMIN = Set.of(Rol.Administrador);

    /** Regla de permiso: método (o * para todos), ruta y roles que la pueden usar. */
    private record Regla(String metodo, Pattern ruta, Set<Rol> roles, String que) {
        boolean aplica(String m, String r) {
            return ("*".equals(metodo) || metodo.equals(m)) && ruta.matcher(r).matches();
        }
    }

    private static Regla regla(String metodo, String ruta, Set<Rol> roles, String que) {
        return new Regla(metodo, Pattern.compile(ruta), roles, que);
    }

    private static final List<Regla> REGLAS = List.of(
            regla("DELETE", "/api/citas/\\d+", ADMIN, "eliminar citas"),
            regla("POST", "/api/citas", RECEPCION, "agendar citas"),
            regla("PUT", "/api/citas/\\d+", RECEPCION, "reprogramar citas"),
            regla("POST", "/api/pacientes", RECEPCION, "registrar pacientes"),
            regla("PUT", "/api/pacientes/\\d+", RECEPCION, "editar pacientes"),
            regla("*", "/api/pacientes/\\d+/(expediente|odontograma.*|estudios)", CLINICO, "ver o modificar el expediente clínico"),
            regla("*", "/api/estudios/.*", CLINICO, "ver radiografías"),
            regla("POST", "/api/fichas-tecnicas", CLINICO, "crear fichas técnicas"),
            regla("PUT", "/api/fichas-tecnicas/\\d+", CLINICO, "editar fichas técnicas"),
            regla("DELETE", "/api/fichas-tecnicas/\\d+", CLINICO, "eliminar fichas técnicas"),
            regla("*", "/api/pacientes/\\d+/(cuenta|tratamientos)", RECEPCION, "ver o registrar cobros"),
            regla("*", "/api/pagos.*", RECEPCION, "ver o registrar cobros"));

    private final Sesiones sesiones;

    public FiltroSesion(Sesiones sesiones) {
        this.sesiones = sesiones;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String ruta = request.getRequestURI();
        return !ruta.startsWith("/api/") || "OPTIONS".equals(request.getMethod())
                || ruta.equals("/api/auth/login") || ruta.equals("/api/agenda/configuracion");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain cadena)
            throws ServletException, IOException {
        Optional<Sesion> sesion = sesiones.validar(token(request));
        if (sesion.isEmpty()) {
            Bitacora.anotar("Motivo: petición sin sesión válida (falta iniciar sesión o el token expiró)");
            responder(response, 401, "Tu sesión expiró o no has iniciado sesión. Vuelve a entrar.");
            return;
        }
        Sesion s = sesion.get();
        String metodo = request.getMethod();
        String ruta = request.getRequestURI();
        for (Regla r : REGLAS) {
            if (r.aplica(metodo, ruta) && !r.roles().contains(s.rol())) {
                Bitacora.anotar("Motivo: {} ({}) no tiene permiso para {}", s.nombre(), s.rol(), r.que());
                responder(response, 403, "Tu rol (" + s.rol() + ") no tiene permiso para " + r.que() + ".");
                return;
            }
        }
        request.setAttribute(Sesiones.ATRIBUTO, s);
        cadena.doFilter(request, response);
    }

    /** El token viaja en "Authorization: Bearer …"; las imágenes de radiografías lo mandan como ?token=… */
    private static String token(HttpServletRequest request) {
        String encabezado = request.getHeader("Authorization");
        if (encabezado != null && encabezado.startsWith("Bearer ")) return encabezado.substring(7).trim();
        return request.getParameter("token");
    }

    private static void responder(HttpServletResponse response, int status, String mensaje) throws IOException {
        response.setStatus(status);
        // Mismo permiso de CORS que AppConfig: así el navegador deja leer el 401/403 aunque la página venga de otro origen.
        response.setHeader("Access-Control-Allow-Origin", "*");
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"status\":" + status + ",\"mensaje\":\"" + mensaje.replace("\"", "'") + "\"}");
    }
}
