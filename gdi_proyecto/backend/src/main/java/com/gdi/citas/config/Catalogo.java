package com.gdi.citas.config;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.gdi.citas.model.TipoMovimiento;

/**
 * Listas cerradas de la clínica. El personal solo elige de estas listas (no escribe a mano), para que los registros
 * sean uniformes y no haya precios ni nombres inventados. El backend rechaza cualquier valor que no esté aquí.
 */
@Component
public class Catalogo {

    public record MaterialCatalogo(String nombre, String unidad) {
    }

    public record TratamientoCatalogo(String concepto, BigDecimal precio) {
    }

    /** Materiales que maneja la clínica, con la unidad en que se cuentan. */
    public static final List<MaterialCatalogo> MATERIALES = List.of(
            new MaterialCatalogo("Ácido grabador", "jeringas"),
            new MaterialCatalogo("Adhesivo dental", "frascos"),
            new MaterialCatalogo("Agujas dentales cortas", "cajas"),
            new MaterialCatalogo("Agujas dentales largas", "cajas"),
            new MaterialCatalogo("Alginato", "bolsas"),
            new MaterialCatalogo("Algodón en rollos", "paquetes"),
            new MaterialCatalogo("Anestesia lidocaína 2%", "cartuchos"),
            new MaterialCatalogo("Baberos desechables", "paquetes"),
            new MaterialCatalogo("Brackets metálicos", "kits"),
            new MaterialCatalogo("Cemento temporal", "tubos"),
            new MaterialCatalogo("Cubrebocas", "cajas"),
            new MaterialCatalogo("Desinfectante de superficies", "litros"),
            new MaterialCatalogo("Eyectores de saliva", "bolsas"),
            new MaterialCatalogo("Fluoruro en gel", "frascos"),
            new MaterialCatalogo("Fresas de diamante", "paquetes"),
            new MaterialCatalogo("Gasas estériles", "paquetes"),
            new MaterialCatalogo("Guantes de nitrilo", "cajas"),
            new MaterialCatalogo("Gutapercha", "cajas"),
            new MaterialCatalogo("Hilo dental", "piezas"),
            new MaterialCatalogo("Hilo de sutura", "sobres"),
            new MaterialCatalogo("Ionómero de vidrio", "kits"),
            new MaterialCatalogo("Ligas de ortodoncia", "bolsas"),
            new MaterialCatalogo("Limas de endodoncia", "cajas"),
            new MaterialCatalogo("Pasta profiláctica", "frascos"),
            new MaterialCatalogo("Puntas de papel", "cajas"),
            new MaterialCatalogo("Resina compuesta A2", "jeringas"),
            new MaterialCatalogo("Resina compuesta A3", "jeringas"),
            new MaterialCatalogo("Yeso dental", "bolsas"));

    /** Lista de precios de la clínica (MXN). Los nombres coinciden con los procedimientos de las citas. */
    public static final List<TratamientoCatalogo> TRATAMIENTOS = List.of(
            precio("Revisión general", 300), precio("Valoración inicial", 300), precio("Limpieza dental", 600),
            precio("Resina", 1200), precio("Incrustación", 3500), precio("Extracción simple", 800),
            precio("Extracción de muela del juicio", 2500), precio("Endodoncia (tratamiento de conductos)", 3500),
            precio("Colocación de brackets", 12000), precio("Ajuste de ortodoncia", 600),
            precio("Toma de medidas para corona o prótesis", 500), precio("Colocación de corona", 4800),
            precio("Ajuste de prótesis", 400), precio("Prótesis parcial removible", 6500), precio("Blanqueamiento dental", 2800),
            precio("Atención de urgencia", 500));

    public static final List<String> MOTIVOS_ENTRADA = List.of("Compra a proveedor", "Devolución de material", "Ajuste por conteo físico");
    public static final List<String> MOTIVOS_SALIDA = List.of("Uso en consulta", "Uso en procedimiento", "Material caducado",
            "Material dañado", "Ajuste por conteo físico");

    private static TratamientoCatalogo precio(String concepto, int pesos) {
        return new TratamientoCatalogo(concepto, BigDecimal.valueOf(pesos).setScale(2));
    }

    public Optional<MaterialCatalogo> material(String nombre) {
        return nombre == null ? Optional.empty()
                : MATERIALES.stream().filter(m -> m.nombre().equalsIgnoreCase(nombre.trim())).findFirst();
    }

    public Optional<TratamientoCatalogo> tratamiento(String concepto) {
        return concepto == null ? Optional.empty()
                : TRATAMIENTOS.stream().filter(t -> t.concepto().equalsIgnoreCase(concepto.trim())).findFirst();
    }

    public List<String> motivos(TipoMovimiento tipo) {
        return tipo == TipoMovimiento.Entrada ? MOTIVOS_ENTRADA : MOTIVOS_SALIDA;
    }
}
