/* Inventario de materiales: existencias, entradas, salidas y aviso de stock bajo (RF-10). */

/** Listas cerradas del backend (materiales, tratamientos con precio y motivos). Se piden una vez. */
const Catalogos = {
    _p: null,
    obtener() { return this._p ??= Api.catalogos().catch(err => { this._p = null; throw err; }); },
};

/** Grupo de opciones para elegir con un clic. items: [{valor, texto, sub}] */
function opcionesHtml(nombre, items, seleccion, lista = false) {
    return `<div class="opciones ${lista ? 'opciones--lista' : ''}" role="radiogroup">${items.map(i => `<label class="opcion">
        <input type="radio" name="${nombre}" value="${esc(String(i.valor))}" ${String(i.valor) === String(seleccion) ? 'checked' : ''}>
        <span>${i.texto}${i.sub ? `<small>${i.sub}</small>` : ''}</span></label>`).join('')}</div>`;
}

/** Número con botones − y + (no hace falta escribir). */
function contadorHtml(nombre, valor, min = 0) {
    return `<div class="contador" data-contador="${nombre}"><button type="button" data-paso="-1" aria-label="Menos">−</button>
        <input type="number" name="${nombre}" value="${valor}" min="${min}" step="1" inputmode="numeric"><button type="button" data-paso="1" aria-label="Más">+</button></div>`;
}
function activarContadores(cont, alCambiar) {
    cont.querySelectorAll('[data-contador]').forEach(c => {
        const input = c.querySelector('input');
        c.querySelectorAll('[data-paso]').forEach(b => b.onclick = () => {
            input.value = Math.max(Number(input.min || 0), Number(input.value || 0) + Number(b.dataset.paso));
            alCambiar?.();
        });
        input.oninput = () => alCambiar?.();
    });
}

const InventarioVista = {
    filtro: 'todos',
    materiales: [],

    iniciar() {
        document.getElementById('inventario-buscar').oninput = debounce(() => this.cargar());
        document.querySelectorAll('#inventario-filtro button').forEach(b => b.onclick = () => {
            this.filtro = b.dataset.filtro;
            document.querySelectorAll('#inventario-filtro button').forEach(x => x.classList.toggle('activo', x === b));
            this.cargar();
        });
        document.getElementById('btn-nuevo-material').onclick = () => this.abrirFormulario();
        this.actualizarAviso();
    },

    /** Número rojo en la pestaña con los materiales en stock bajo. */
    async actualizarAviso() {
        try {
            const bajos = await Api.materiales('', true);
            const tab = document.querySelector('#tabs [data-vista=inventario]');
            tab.querySelector('.tab__aviso')?.remove();
            if (bajos.length) tab.insertAdjacentHTML('beforeend', `<span class="tab__aviso" title="Materiales en stock bajo">${bajos.length}</span>`);
        } catch { /* el aviso es opcional */ }
    },

    async cargar() {
        const cont = document.getElementById('tabla-inventario');
        cont.innerHTML = '<div class="cargando"></div>';
        try {
            const q = document.getElementById('inventario-buscar').value.trim();
            this.materiales = await Api.materiales(q, this.filtro === 'bajos');
            this.actualizarAviso();
            if (!this.materiales.length) {
                cont.innerHTML = vacio(this.filtro === 'bajos' ? 'Ningún material está en stock bajo.' : 'No hay materiales registrados.', 'lista');
                return;
            }
            cont.innerHTML = `<table class="tabla"><thead><tr><th>Material</th><th>Existencia</th><th>Mínimo</th><th>Actualizado</th><th></th></tr></thead>
                <tbody>${this.materiales.map(m => `<tr data-id="${m.id}">
                    <td><strong>${esc(m.nombre)}</strong><small>${esc(m.unidad || 'unidades')}</small></td>
                    <td><strong>${m.cantidadActual}</strong> ${m.bajoStock ? '<span class="badge badge--stock-bajo">Stock bajo</span>' : ''}</td>
                    <td>${m.nivelMinimo}</td>
                    <td><small>${m.actualizado ? esc(Fecha.corta(m.actualizado.slice(0, 10))) + ' ' + Fecha.hora12(m.actualizado.slice(11)) : '—'}</small></td>
                    <td class="acciones">
                        <button class="btn btn--suave btn--chico" data-accion="Entrada">${icono('mas')}Entrada</button>
                        <button class="btn btn--borde btn--chico" data-accion="Salida">${icono('siguiente')}Salida</button>
                    </td></tr>`).join('')}</tbody></table>`;
            cont.querySelectorAll('tbody tr').forEach(tr => tr.onclick = e => {
                const m = this.materiales.find(x => x.id === Number(tr.dataset.id));
                const accion = e.target.closest('[data-accion]')?.dataset.accion;
                if (accion) this.abrirMovimiento(m, accion); else this.verHistorial(m);
            });
        } catch (err) {
            cont.innerHTML = `<p class="error-form">${esc(err.message)}</p>`;
        }
    },

    async abrirFormulario(m) {
        let cat;
        try { cat = await Catalogos.obtener(); } catch (err) { toast(err.message, 'error'); return; }
        const registrados = new Set((await Api.materiales('', false).catch(() => [])).map(x => x.nombre.toLowerCase()));
        const disponibles = cat.materiales.filter(x => !registrados.has(x.nombre.toLowerCase()));
        if (!m && !disponibles.length) { toast('Todos los materiales del catálogo ya están dados de alta.', 'info'); return; }
        const cuerpo = Modal.abrir(m ? `Editar ${m.nombre}` : 'Dar de alta un material', `
            <form id="form-material" novalidate>
                <p class="error-form" id="material-error" hidden></p>
                ${m ? `<label class="campo"><span class="campo__etiqueta">Material</span>
                        <span class="dato-fijo">${esc(m.nombre)} · se cuenta en ${esc(m.unidad || 'unidades')}</span></label>`
                    : `<label class="campo"><span class="campo__etiqueta">Material <b class="req">*</b></span>
                        <select name="nombre"><option value="">Elige un material de la lista…</option>
                        ${disponibles.map(x => `<option value="${esc(x.nombre)}">${esc(x.nombre)} (${esc(x.unidad)})</option>`).join('')}</select>
                        <span class="campo__error" data-error="nombre"></span></label>`}
                <div class="fila-campos">
                    ${m ? '' : `<label class="campo"><span class="campo__etiqueta">Existencia inicial</span>${contadorHtml('cantidadInicial', 0)}
                        <span class="campo__error" data-error="cantidadInicial"></span></label>`}
                    <label class="campo"><span class="campo__etiqueta">Mínimo para reponer <b class="req">*</b></span>${contadorHtml('nivelMinimo', m ? m.nivelMinimo : 2)}
                        <span class="campo__error" data-error="nivelMinimo"></span></label>
                </div>
                <p class="campo__ayuda">Solo se pueden dar de alta materiales del catálogo de la clínica. Cuando la existencia llegue al mínimo, aparece como <b>Stock bajo</b>.</p>
                <div class="acciones-form">
                    <button type="button" class="btn btn--borde" data-cerrar>Cancelar</button>
                    <button type="submit" class="btn btn--primario">${icono('check')}Guardar</button>
                </div>
            </form>`, { chico: true });
        const form = cuerpo.querySelector('form');
        activarContadores(form);
        form.onsubmit = async e => {
            e.preventDefault();
            const datos = {
                nombre: m ? m.nombre : form.nombre.value,
                nivelMinimo: Number(form.nivelMinimo.value || 0),
                cantidadInicial: m ? null : Number(form.cantidadInicial.value || 0),
            };
            if (!datos.nombre) return mostrarErrorFormulario(cuerpo, '#material-error', { message: 'Elige el material de la lista.', campos: { nombre: 'Elige un material.' } });
            try {
                await (m ? Api.actualizarMaterial(m.id, datos) : Api.crearMaterial(datos));
                Modal.cerrar();
                toast(m ? 'Material actualizado.' : 'Material dado de alta.');
                this.cargar();
            } catch (err) { mostrarErrorFormulario(cuerpo, '#material-error', err); }
        };
    },

    async abrirMovimiento(m, tipo) {
        let cat;
        try { cat = await Catalogos.obtener(); } catch (err) { toast(err.message, 'error'); return; }
        const entrada = tipo === 'Entrada';
        const motivos = entrada ? cat.motivosEntrada : cat.motivosSalida;
        const cuerpo = Modal.abrir(`${entrada ? 'Entrada' : 'Salida'} de ${m.nombre}`, `
            <form novalidate>
                <p class="error-form" id="mov-error" hidden></p>
                <p class="aviso aviso--info">Existencia actual: <b>${m.cantidadActual} ${esc(m.unidad || 'unidades')}</b> · mínimo ${m.nivelMinimo}</p>
                <label class="campo"><span class="campo__etiqueta">Cantidad que ${entrada ? 'llega' : 'sale'} (${esc(m.unidad || 'unidades')}) <b class="req">*</b></span>
                    ${contadorHtml('cantidad', 1, 1)}
                    <span class="campo__error" data-error="cantidad"></span></label>
                <div class="campo"><span class="campo__etiqueta">Motivo <b class="req">*</b></span>
                    ${opcionesHtml('nota', motivos.map(x => ({ valor: x, texto: esc(x) })), motivos[0])}</div>
                <p class="campo__ayuda" id="mov-ayuda"></p>
                <div class="acciones-form">
                    <button type="button" class="btn btn--borde" data-cerrar>Cancelar</button>
                    <button type="submit" class="btn ${entrada ? 'btn--verde' : 'btn--primario'}">${icono('check')}Registrar ${entrada ? 'entrada' : 'salida'}</button>
                </div>
            </form>`, { chico: true });
        const form = cuerpo.querySelector('form');
        const ayuda = () => {
            const n = Number(form.cantidad.value || 0);
            const queda = entrada ? m.cantidadActual + n : m.cantidadActual - n;
            cuerpo.querySelector('#mov-ayuda').textContent = queda < 0
                ? `No alcanza: solo hay ${m.cantidadActual}.` : `Quedarán ${queda}${queda <= m.nivelMinimo ? ' (stock bajo)' : ''}.`;
        };
        activarContadores(form, ayuda); ayuda();
        form.onsubmit = async e => {
            e.preventDefault();
            try {
                const r = await Api.moverMaterial(m.id, { tipo, cantidad: Number(form.cantidad.value), nota: form.nota.value, usuarioId: App.usuario.id });
                Modal.cerrar();
                toast(`${tipo} registrada: ${r.nombre} quedó en ${r.cantidadActual}.`, r.bajoStock ? 'info' : 'ok');
                this.cargar();
            } catch (err) { mostrarErrorFormulario(cuerpo, '#mov-error', err); }
        };
    },

    async verHistorial(m) {
        const cuerpo = Modal.abrir(`Historial de ${m.nombre}`, '<div class="cargando"></div>');
        try {
            const movs = await Api.movimientos(m.id);
            cuerpo.innerHTML = `<p>Existencia actual: <b>${m.cantidadActual} ${esc(m.unidad || 'unidades')}</b> · mínimo ${m.nivelMinimo}
                ${m.bajoStock ? '<span class="badge badge--stock-bajo">Stock bajo</span>' : ''}</p>
                ${movs.length ? `<table class="tabla"><thead><tr><th>Fecha</th><th>Movimiento</th><th>Quedó en</th><th>Registró</th></tr></thead>
                <tbody>${movs.map(v => `<tr>
                    <td><small>${esc(Fecha.corta(v.fecha.slice(0, 10)))} ${Fecha.hora12(v.fecha.slice(11))}</small></td>
                    <td><strong class="${v.tipo === 'Entrada' ? 'texto-verde' : 'texto-rojo'}">${v.tipo === 'Entrada' ? '+' : '−'}${v.cantidad}</strong>
                        ${v.nota ? `<small>${esc(v.nota)}</small>` : ''}</td>
                    <td>${v.existenciaDespues ?? '—'}</td>
                    <td><small>${esc(v.usuarioNombre || '—')}</small></td></tr>`).join('')}</tbody></table>`
                    : vacio('Este material todavía no tiene entradas ni salidas.', 'lista')}
                <div class="acciones-form">
                    <button class="btn btn--borde" id="mat-editar">${icono('editar')}Cambiar mínimo</button>
                    <button class="btn btn--suave" id="mat-entrada">${icono('mas')}Entrada</button>
                    <button class="btn btn--primario" id="mat-salida">${icono('siguiente')}Salida</button>
                </div>`;
            cuerpo.querySelector('#mat-editar').onclick = () => this.abrirFormulario(m);
            cuerpo.querySelector('#mat-entrada').onclick = () => this.abrirMovimiento(m, 'Entrada');
            cuerpo.querySelector('#mat-salida').onclick = () => this.abrirMovimiento(m, 'Salida');
        } catch (err) { cuerpo.innerHTML = `<p class="error-form">${esc(err.message)}</p>`; }
    },
};

/** Muestra el mensaje del backend y marca los campos con error. */
function mostrarErrorFormulario(cuerpo, selector, err) {
    cuerpo.querySelectorAll('[data-error]').forEach(el => el.textContent = '');
    Object.entries(err.campos || {}).forEach(([campo, msg]) => {
        const el = cuerpo.querySelector(`[data-error=${campo}]`);
        if (el) el.textContent = msg;
    });
    const caja = cuerpo.querySelector(selector);
    caja.textContent = err.message;
    caja.hidden = false;
}
