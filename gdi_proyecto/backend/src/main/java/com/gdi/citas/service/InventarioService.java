package com.gdi.citas.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gdi.citas.config.Bitacora;
import com.gdi.citas.config.Catalogo;
import com.gdi.citas.dto.InventarioDtos.MaterialRequest;
import com.gdi.citas.dto.InventarioDtos.MaterialResponse;
import com.gdi.citas.dto.InventarioDtos.MovimientoRequest;
import com.gdi.citas.dto.InventarioDtos.MovimientoResponse;
import com.gdi.citas.exception.RecursoNoEncontradoException;
import com.gdi.citas.exception.ReglaNegocioException;
import com.gdi.citas.model.Material;
import com.gdi.citas.model.MovimientoInventario;
import com.gdi.citas.model.TipoMovimiento;
import com.gdi.citas.repository.MaterialRepository;
import com.gdi.citas.repository.MovimientoInventarioRepository;
import com.gdi.citas.repository.UsuarioRepository;

/**
 * Inventario de materiales (RF-10). Reglas:
 * - El nombre del material no se repite.
 * - La existencia nunca queda negativa: no se puede sacar más de lo que hay.
 * - Cada entrada o salida queda registrada con quién la hizo y con cuánto quedó la existencia.
 * - Un material está en "stock bajo" cuando su existencia llega al mínimo.
 * - El nombre, la unidad y el motivo de cada movimiento se eligen de listas cerradas (Catalogo): nadie los escribe a mano.
 */
@Service
public class InventarioService {

    private final MaterialRepository materialRepository;
    private final MovimientoInventarioRepository movimientoRepository;
    private final UsuarioRepository usuarioRepository;
    private final Catalogo catalogo;
    private final Clock clock;

    public InventarioService(MaterialRepository materialRepository, MovimientoInventarioRepository movimientoRepository,
                             UsuarioRepository usuarioRepository, Catalogo catalogo, Clock clock) {
        this.materialRepository = materialRepository;
        this.movimientoRepository = movimientoRepository;
        this.usuarioRepository = usuarioRepository;
        this.catalogo = catalogo;
        this.clock = clock;
    }

    /** El material debe estar en la lista de la clínica; de ahí salen su nombre exacto y su unidad. */
    private Catalogo.MaterialCatalogo delCatalogo(String nombre) {
        return catalogo.material(nombre).orElseThrow(() ->
                new ReglaNegocioException("Elige el material de la lista; «" + nombre + "» no está en el catálogo de la clínica."));
    }

    @Transactional(readOnly = true)
    public List<MaterialResponse> listar(String q, boolean soloBajos) {
        String filtro = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        return materialRepository.findAllByOrderByNombreAsc().stream()
                .filter(m -> filtro.isEmpty() || m.getNombre().toLowerCase(Locale.ROOT).contains(filtro))
                .filter(m -> !soloBajos || m.bajoStock())
                .map(MaterialResponse::de).toList();
    }

    @Transactional
    public MaterialResponse crear(MaterialRequest req) {
        Catalogo.MaterialCatalogo cat = delCatalogo(req.nombre());
        String nombre = cat.nombre();
        materialRepository.findFirstByNombreIgnoreCase(nombre).ifPresent(m -> {
            throw ReglaNegocioException.conflicto("Ya existe un material llamado «" + m.getNombre() + "».");
        });
        Material m = new Material();
        m.setNombre(nombre);
        m.setUnidad(cat.unidad());
        m.setNivelMinimo(req.nivelMinimo());
        m.setCantidadActual(req.cantidadInicial() == null ? 0 : req.cantidadInicial());
        m.setActualizado(ahora());
        materialRepository.save(m);
        Bitacora.anotar("Material #{} dado de alta: {} · existencia {} · mínimo {}", m.getId(), m.getNombre(),
                m.getCantidadActual(), m.getNivelMinimo());
        return MaterialResponse.de(m);
    }

    @Transactional
    public MaterialResponse actualizar(Integer id, MaterialRequest req) {
        Material m = buscar(id);
        Catalogo.MaterialCatalogo cat = delCatalogo(req.nombre());
        String nombre = cat.nombre();
        materialRepository.findFirstByNombreIgnoreCase(nombre).filter(otro -> !otro.getId().equals(id)).ifPresent(otro -> {
            throw ReglaNegocioException.conflicto("Ya existe un material llamado «" + otro.getNombre() + "».");
        });
        m.setNombre(nombre);
        m.setUnidad(cat.unidad());
        m.setNivelMinimo(req.nivelMinimo());
        m.setActualizado(ahora());
        Bitacora.anotar("Material #{} actualizado: {} · mínimo {}", id, nombre, req.nivelMinimo());
        return MaterialResponse.de(m);
    }

    /** Registra una entrada o salida y ajusta la existencia. Una salida no puede dejarla negativa. */
    @Transactional
    public MaterialResponse registrarMovimiento(Integer id, MovimientoRequest req) {
        Material m = buscar(id);
        String motivo = catalogo.motivos(req.tipo()).stream()
                .filter(x -> x.equalsIgnoreCase(req.nota() == null ? "" : req.nota().trim())).findFirst()
                .orElseThrow(() -> new ReglaNegocioException("Elige el motivo de la " + req.tipo().name().toLowerCase()
                        + " de la lista: " + String.join(", ", catalogo.motivos(req.tipo())) + "."));
        int antes = m.getCantidadActual();
        int despues = req.tipo() == TipoMovimiento.Entrada ? antes + req.cantidad() : antes - req.cantidad();
        if (despues < 0) {
            throw new ReglaNegocioException("Solo hay " + antes + " " + unidad(m) + " de " + m.getNombre()
                    + "; no se pueden sacar " + req.cantidad() + ".");
        }
        m.setCantidadActual(despues);
        m.setActualizado(ahora());

        MovimientoInventario mov = new MovimientoInventario();
        mov.setMaterial(m);
        mov.setTipo(req.tipo());
        mov.setCantidad(req.cantidad());
        mov.setExistenciaDespues(despues);
        mov.setNota(motivo);
        mov.setUsuario(req.usuarioId() == null ? null : usuarioRepository.findById(req.usuarioId()).orElse(null));
        mov.setFecha(ahora());
        movimientoRepository.save(mov);

        Bitacora.anotar("{} de {} {} de {}: existencia {} -> {}{}", req.tipo(), req.cantidad(), unidad(m), m.getNombre(),
                antes, despues, m.bajoStock() ? " (STOCK BAJO: mínimo " + m.getNivelMinimo() + ")" : "");
        return MaterialResponse.de(m);
    }

    @Transactional(readOnly = true)
    public List<MovimientoResponse> movimientos(Integer id) {
        buscar(id);
        return movimientoRepository.findByMaterialIdOrderByFechaDescIdDesc(id).stream().map(MovimientoResponse::de).toList();
    }

    private Material buscar(Integer id) {
        return materialRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Material no encontrado: " + id));
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES);
    }

    private static String unidad(Material m) {
        return m.getUnidad() == null ? "unidades" : m.getUnidad();
    }

    private static String limpiar(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
