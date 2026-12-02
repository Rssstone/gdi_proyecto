/* Comunicación con la API REST de Spring Boot. */

// Servido por nginx (Docker, puerto 80) o por el mismo backend: rutas relativas.
// Abierto como archivo o con otro servidor de desarrollo (p. ej. Live Server): backend local en 8080.
// En la nube se define window.GDI_API_URL en js/config.js con la IP de la máquina virtual de Azure.
const API_BASE = window.GDI_API_URL
    || (location.protocol.startsWith('http') && ['', '80', '443', '8080'].includes(location.port)
        ? '/api'
        : 'http://localhost:8080/api');

class ErrorApi extends Error {
    constructor(mensaje, status, campos) {
        super(mensaje);
        this.status = status;
        this.campos = campos || {};
    }
}

async function peticion(ruta, { metodo = 'GET', cuerpo, params, formulario } = {}) {
    const url = new URL(API_BASE + ruta, location.href);
    Object.entries(params || {}).forEach(([k, v]) => { if (v !== undefined && v !== null && v !== '') url.searchParams.set(k, v); });

    // Cada petición lleva el token que entregó el inicio de sesión (el backend rechaza las que no lo traen).
    const encabezados = cuerpo ? { 'Content-Type': 'application/json' } : {};
    const token = leerSesion()?.token;
    if (token) encabezados.Authorization = `Bearer ${token}`;

    let res;
    try {
        res = await fetch(url, {
            method: metodo,
            headers: encabezados,
            // Los archivos viajan como multipart/form-data (el navegador pone el encabezado).
            body: formulario ?? (cuerpo ? JSON.stringify(cuerpo) : undefined),
        });
    } catch {
        throw new ErrorApi('No hay conexión con el servidor. Verifica que el backend esté encendido.', 0);
    }
    // Sesión vencida (o backend reiniciado): se vuelve a la pantalla de inicio de sesión.
    if (res.status === 401 && ruta !== '/auth/login') {
        borrarSesion();
        location.reload();
        throw new ErrorApi('Tu sesión expiró. Vuelve a iniciar sesión.', 401);
    }
    if (res.status === 204) return null;
    const datos = await res.json().catch(() => null);
    if (!res.ok) throw new ErrorApi(datos?.mensaje || `Error del servidor (${res.status})`, res.status, datos?.campos);
    return datos;
}

const Api = {
    login: (email, password) => peticion('/auth/login', { metodo: 'POST', cuerpo: { email, password } }),
    salir: () => peticion('/auth/salir', { metodo: 'POST' }).catch(() => null),
    odontologos: () => peticion('/usuarios/odontologos'),

    configuracion: () => peticion('/agenda/configuracion'),
    disponibilidad: (fecha, odontologoId, excluirCitaId, duracion) =>
        peticion('/agenda/disponibilidad', { params: { fecha, odontologoId, excluirCitaId, duracion } }),
    resumen: (desde, hasta, odontologoId) => peticion('/agenda/resumen', { params: { desde, hasta, odontologoId } }),

    citas: (filtros) => peticion('/citas', { params: filtros }),
    cita: (id) => peticion(`/citas/${id}`),
    crearCita: (datos) => peticion('/citas', { metodo: 'POST', cuerpo: datos }),
    actualizarCita: (id, datos) => peticion(`/citas/${id}`, { metodo: 'PUT', cuerpo: datos }),
    cambiarEstado: (id, estado, nota) => peticion(`/citas/${id}/estado`, { metodo: 'PATCH', cuerpo: { estado, nota } }),
    eliminarCita: (id) => peticion(`/citas/${id}`, { metodo: 'DELETE' }),

    pacientes: (q) => peticion('/pacientes', { params: { q } }),
    crearPaciente: (datos) => peticion('/pacientes', { metodo: 'POST', cuerpo: datos }),
    actualizarPaciente: (id, datos) => peticion(`/pacientes/${id}`, { metodo: 'PUT', cuerpo: datos }),

    expediente: (pacienteId, fecha) => peticion(`/pacientes/${pacienteId}/expediente`, { params: { fecha } }),
    historialOdontograma: (pacienteId) => peticion(`/pacientes/${pacienteId}/odontograma/historial`),
    guardarExpediente: (pacienteId, datos) => peticion(`/pacientes/${pacienteId}/expediente`, { metodo: 'PUT', cuerpo: datos }),
    guardarDiente: (pacienteId, numero, datos) =>
        peticion(`/pacientes/${pacienteId}/odontograma/${numero}`, { metodo: 'PUT', cuerpo: datos }),

    estudios: (pacienteId) => peticion(`/pacientes/${pacienteId}/estudios`),
    subirEstudio: (pacienteId, formData) => peticion(`/pacientes/${pacienteId}/estudios`, { metodo: 'POST', formulario: formData }),
    // Las imágenes no pueden mandar encabezados: el token va en la URL.
    urlEstudio: (id) => { const u = new URL(`${API_BASE}/estudios/${id}/archivo`, location.href); u.searchParams.set('token', leerSesion()?.token || ''); return u.href; },
    eliminarEstudio: (id) => peticion(`/estudios/${id}`, { metodo: 'DELETE' }),

    fichas: (pacienteId) => peticion('/fichas-tecnicas', { params: { pacienteId } }),
    crearFicha: (datos) => peticion('/fichas-tecnicas', { metodo: 'POST', cuerpo: datos }),
    actualizarFicha: (id, datos) => peticion(`/fichas-tecnicas/${id}`, { metodo: 'PUT', cuerpo: datos }),
    eliminarFicha: (id) => peticion(`/fichas-tecnicas/${id}`, { metodo: 'DELETE' }),

    // Inventario de materiales (RF-10)
    catalogos: () => peticion('/catalogos'),
    materiales: (q, soloBajos) => peticion('/inventario', { params: { q, soloBajos } }),
    crearMaterial: (datos) => peticion('/inventario', { metodo: 'POST', cuerpo: datos }),
    actualizarMaterial: (id, datos) => peticion(`/inventario/${id}`, { metodo: 'PUT', cuerpo: datos }),
    moverMaterial: (id, datos) => peticion(`/inventario/${id}/movimientos`, { metodo: 'POST', cuerpo: datos }),
    movimientos: (id) => peticion(`/inventario/${id}/movimientos`),

    // Pagos
    cuenta: (pacienteId) => peticion(`/pacientes/${pacienteId}/cuenta`),
    agregarTratamiento: (pacienteId, datos) => peticion(`/pacientes/${pacienteId}/tratamientos`, { metodo: 'POST', cuerpo: datos }),
    pagar: (datos) => peticion('/pagos', { metodo: 'POST', cuerpo: datos }),
    saldos: () => peticion('/pagos/saldos'),
    caja: (desde, hasta) => peticion('/pagos/caja', { params: { desde, hasta } }),
};
