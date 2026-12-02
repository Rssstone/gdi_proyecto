/* Pagos: caja del día, pacientes con saldo, estado de cuenta, cobros y recibos. */

const dinero = n => '$' + Number(n || 0).toLocaleString('es-MX', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const METODOS = ['Efectivo', 'Tarjeta', 'Transferencia'];

const PagosVista = {
    iniciar() {
        document.getElementById('btn-registrar-cobro').onclick = () => this.elegirPaciente();
    },

    async cargar() {
        const cont = document.getElementById('contenido-pagos');
        cont.innerHTML = '<div class="cargando"></div>';
        try {
            const [caja, saldos] = await Promise.all([Api.caja(App.hoy, App.hoy), Api.saldos()]);
            cont.innerHTML = `
                <h4 class="subtitulo">Caja de hoy</h4>
                <div class="caja">
                    <div class="caja__total"><small>Cobrado hoy</small><b>${dinero(caja.total)}</b><span>${caja.pagos.length} pago(s)</span></div>
                    ${METODOS.map(m => `<div class="caja__metodo"><small>${m}</small><b>${dinero(caja.porMetodo[m])}</b></div>`).join('')}
                </div>
                ${caja.pagos.length ? `<table class="tabla" id="tabla-caja"><thead><tr><th>Folio</th><th>Paciente</th><th>Concepto</th><th>Forma</th><th>Monto</th></tr></thead>
                    <tbody>${caja.pagos.map(p => `<tr data-id="${p.id}">
                        <td><strong>${p.folio}</strong><small>${Fecha.hora12(p.fecha.slice(11))}</small></td>
                        <td>${esc(p.pacienteNombre)}</td><td>${esc(p.concepto || '—')}</td><td>${esc(p.metodo || '—')}</td>
                        <td><strong>${dinero(p.monto)}</strong></td></tr>`).join('')}</tbody></table>` : '<p class="texto-suave">Todavía no hay cobros hoy.</p>'}
                <h4 class="subtitulo">Pacientes con saldo pendiente</h4>
                ${saldos.length ? `<table class="tabla" id="tabla-saldos"><thead><tr><th>Paciente</th><th>Teléfono</th><th>Debe</th><th></th></tr></thead>
                    <tbody>${saldos.map(s => `<tr data-id="${s.pacienteId}">
                        <td><strong>${esc(s.pacienteNombre)}</strong><small>${s.tratamientosConSaldo} tratamiento(s) con saldo</small></td>
                        <td>${esc(s.telefono || '—')}</td><td><strong class="texto-rojo">${dinero(s.saldo)}</strong></td>
                        <td class="acciones"><button class="btn btn--suave btn--chico">${icono('lista')}Ver cuenta</button></td></tr>`).join('')}</tbody></table>`
                    : vacio('Ningún paciente tiene saldo pendiente.', 'check')}`;
            cont.querySelectorAll('#tabla-caja tbody tr').forEach(tr => tr.onclick = () =>
                Recibo.mostrar(caja.pagos.find(p => p.id === Number(tr.dataset.id))));
            cont.querySelectorAll('#tabla-saldos tbody tr').forEach(tr => tr.onclick = () => Cuenta.abrir(Number(tr.dataset.id)));
        } catch (err) {
            cont.innerHTML = `<p class="error-form">${esc(err.message)}</p>`;
        }
    },

    elegirPaciente() {
        const cuerpo = Modal.abrir('Registrar cobro', `<p>Busca al paciente que va a pagar.</p><div id="cobro-paciente"></div>`, { chico: true });
        SelectorPaciente.montar(cuerpo.querySelector('#cobro-paciente'), null, {
            alElegir: p => { if (p) Cuenta.abrir(p.id); },
            alCrearNuevo: nombre => PacientesVista.abrirFormulario({ nombreCompleto: nombre }, nuevo => Cuenta.abrir(nuevo.id)),
        });
    },
};

/** Estado de cuenta de un paciente: tratamientos, lo pagado, lo que debe y los pagos. */
const Cuenta = {
    async abrir(pacienteId, { cita } = {}) {
        const cuerpo = Modal.abrir('Estado de cuenta', '<div class="cargando"></div>', { grande: true });
        try {
            const [c, cat] = await Promise.all([Api.cuenta(pacienteId), Catalogos.obtener()]);
            cuerpo.innerHTML = `
                <div class="cuenta__cabecera">
                    <div><h4>${esc(c.pacienteNombre)}</h4><small>${esc(c.telefono || '')}</small></div>
                    <div class="cuenta__resumen">
                        <div><small>Total cobrado</small><b>${dinero(c.totalCargos)}</b></div>
                        <div><small>Pagado</small><b class="texto-verde">${dinero(c.totalPagado)}</b></div>
                        <div><small>Saldo</small><b class="${Number(c.saldo) > 0 ? 'texto-rojo' : 'texto-verde'}">${dinero(c.saldo)}</b></div>
                    </div>
                </div>
                ${App.puede('gestion') && c.tratamientos.some(t => Number(t.saldo) > 0)
                    ? `<div class="acciones-form" style="justify-content:flex-start"><button class="btn btn--verde" id="cuenta-pagar">${icono('dinero')}Registrar pago</button></div>` : ''}
                <h4 class="subtitulo">Tratamientos</h4>
                ${c.tratamientos.length ? `<table class="tabla"><thead><tr><th>Fecha</th><th>Concepto</th><th>Costo</th><th>Pagado</th><th>Saldo</th><th></th></tr></thead>
                    <tbody>${c.tratamientos.map(t => `<tr data-id="${t.id}">
                        <td><small>${esc(Fecha.corta(t.fecha))}</small></td>
                        <td><strong>${esc(t.concepto)}</strong>${t.citaId ? `<small>Cita #${t.citaId}</small>` : ''}</td>
                        <td>${dinero(t.costo)}</td><td>${dinero(t.pagado)}</td>
                        <td><strong class="${Number(t.saldo) > 0 ? 'texto-rojo' : 'texto-verde'}">${Number(t.saldo) > 0 ? dinero(t.saldo) : 'Pagado'}</strong></td>
                        <td class="acciones">${Number(t.saldo) > 0 && App.puede('gestion') ? `<button class="btn btn--verde btn--chico" data-cobrar="${t.id}">${icono('check')}Cobrar</button>` : ''}</td>
                    </tr>`).join('')}</tbody></table>` : '<p class="texto-suave">Sin tratamientos por cobrar.</p>'}
                ${App.puede('gestion') ? `<form id="form-tratamiento" class="form-linea" novalidate>
                    <p class="error-form" id="trat-error" hidden></p>
                    <div class="fila-campos">
                        <label class="campo"><span class="campo__etiqueta">Agregar tratamiento por cobrar (lista de precios)</span>
                            <select name="concepto"><option value="">Elige el tratamiento…</option>
                            ${cat.tratamientos.map(x => `<option value="${esc(x.concepto)}">${esc(x.concepto)} — ${dinero(x.precio)}</option>`).join('')}</select>
                            <span class="campo__error" data-error="concepto"></span></label>
                        <label class="campo"><span class="campo__etiqueta">Precio</span><span class="dato-fijo" id="trat-precio">—</span></label>
                    </div>
                    <div class="acciones-form"><button type="submit" class="btn btn--suave">${icono('mas')}Agregar tratamiento</button></div>
                </form>` : ''}
                <h4 class="subtitulo">Pagos</h4>
                ${c.pagos.length ? `<table class="tabla" id="tabla-pagos"><thead><tr><th>Folio</th><th>Fecha</th><th>Concepto</th><th>Forma</th><th>Monto</th></tr></thead>
                    <tbody>${c.pagos.map(p => `<tr data-id="${p.id}"><td><strong>${p.folio}</strong></td>
                        <td><small>${esc(Fecha.corta(p.fecha.slice(0, 10)))} ${Fecha.hora12(p.fecha.slice(11))}</small></td>
                        <td>${esc(p.concepto || '—')}</td><td>${esc(p.metodo || '—')}</td><td><strong>${dinero(p.monto)}</strong></td></tr>`).join('')}</tbody></table>`
                    : '<p class="texto-suave">Todavía no hay pagos.</p>'}`;
            cuerpo.querySelectorAll('[data-cobrar]').forEach(b => b.onclick = () =>
                this.cobrar(c, c.tratamientos.find(t => t.id === Number(b.dataset.cobrar))));
            cuerpo.querySelectorAll('#tabla-pagos tbody tr').forEach(tr => tr.onclick = () =>
                Recibo.mostrar(c.pagos.find(p => p.id === Number(tr.dataset.id))));
            cuerpo.querySelector('#cuenta-pagar')?.addEventListener('click', () =>
                this.cobrar(c, c.tratamientos.find(t => Number(t.saldo) > 0)));
            const form = cuerpo.querySelector('#form-tratamiento');
            if (form) {
                const precio = () => {
                    const x = cat.tratamientos.find(t => t.concepto === form.concepto.value);
                    cuerpo.querySelector('#trat-precio').textContent = x ? dinero(x.precio) : '—';
                };
                form.concepto.onchange = precio;
                if (cita) {
                    const motivo = (cita.motivo || '').toLowerCase();
                    const x = cita.urgente ? cat.tratamientos.find(t => t.concepto === 'Atención de urgencia')
                        : cat.tratamientos.find(t => t.concepto.toLowerCase() === motivo);
                    if (x) form.concepto.value = x.concepto;
                    precio();
                }
                form.onsubmit = async e => {
                    e.preventDefault();
                    if (!form.concepto.value) return mostrarErrorFormulario(cuerpo, '#trat-error', { message: 'Elige el tratamiento de la lista.', campos: { concepto: 'Elige un tratamiento.' } });
                    try {
                        await Api.agregarTratamiento(pacienteId, { concepto: form.concepto.value, citaId: cita?.id ?? null, fecha: cita?.fecha ?? null });
                        toast('Tratamiento agregado a la cuenta.');
                        this.abrir(pacienteId);
                    } catch (err) { mostrarErrorFormulario(cuerpo, '#trat-error', err); }
                };
            }
        } catch (err) { cuerpo.innerHTML = `<p class="error-form">${esc(err.message)}</p>`; }
    },

    /** Montos con un clic: liquidar, la mitad, u "Otro monto" para un abono que el paciente decida. */
    montos(saldo) {
        const s = Number(saldo);
        const ops = [{ valor: s.toFixed(2), texto: `Liquidar ${dinero(s)}`, sub: 'paga todo lo que debe' }];
        const mitad = Math.round(s / 2 / 50) * 50;
        if (mitad >= 100 && mitad < s) ops.push({ valor: mitad.toFixed(2), texto: `Mitad ${dinero(mitad)}`, sub: 'abona la mitad' });
        ops.push({ valor: 'otro', texto: 'Otro monto', sub: 'abono personalizado' });
        return ops;
    },

    cobrar(c, t) {
        const conSaldo = c.tratamientos.filter(x => Number(x.saldo) > 0);
        const cuerpo = Modal.abrir(`Registrar pago · ${c.pacienteNombre}`, `
            <form novalidate>
                <p class="error-form" id="pago-error" hidden></p>
                <div class="campo"><span class="campo__etiqueta">¿A qué tratamiento se abona? <b class="req">*</b></span>
                    ${opcionesHtml('tratamiento', conSaldo.map(x => ({ valor: x.id, texto: `<b>${esc(x.concepto)}</b> <span>debe ${dinero(x.saldo)}</span>`,
                        sub: `${esc(Fecha.corta(x.fecha))} · costo ${dinero(x.costo)} · pagado ${dinero(x.pagado)}` })), t.id, true)}</div>
                <div class="campo"><span class="campo__etiqueta">Monto <b class="req">*</b></span><div id="pago-montos"></div>
                    <label class="campo" id="pago-otro" hidden style="margin:10px 0 0"><span class="campo__etiqueta">¿Cuánto abona?</span>
                        <input type="number" name="otroMonto" min="1" step="1" placeholder="Ej. 250" inputmode="decimal"></label>
                    <span class="campo__error" data-error="monto"></span></div>
                <div class="campo"><span class="campo__etiqueta">Forma de pago <b class="req">*</b></span>
                    ${opcionesHtml('metodo', METODOS.map(m => ({ valor: m, texto: m })), 'Efectivo')}</div>
                <div class="acciones-form">
                    <button type="button" class="btn btn--borde" id="pago-volver">Volver</button>
                    <button type="submit" class="btn btn--verde">${icono('check')}Registrar pago</button>
                </div>
            </form>`);
        cuerpo.querySelector('#pago-volver').onclick = () => this.abrir(c.pacienteId);
        const form = cuerpo.querySelector('form');
        const otro = cuerpo.querySelector('#pago-otro');
        const pintarMontos = () => {
            const x = conSaldo.find(y => y.id === Number(form.tratamiento.value));
            cuerpo.querySelector('#pago-montos').innerHTML = opcionesHtml('monto', this.montos(x.saldo), Number(x.saldo).toFixed(2));
            form.otroMonto.max = x.saldo;
            otro.hidden = true;
            cuerpo.querySelectorAll('input[name=monto]').forEach(r => r.onchange = () => {
                otro.hidden = form.monto.value !== 'otro';
                if (!otro.hidden) form.otroMonto.focus();
            });
        };
        form.querySelectorAll('input[name=tratamiento]').forEach(r => r.onchange = pintarMontos);
        pintarMontos();
        form.onsubmit = async e => {
            e.preventDefault();
            const x = conSaldo.find(y => y.id === Number(form.tratamiento.value));
            const monto = form.monto.value === 'otro' ? Number(form.otroMonto.value) : Number(form.monto.value);
            if (!(monto > 0) || monto > Number(x.saldo)) {
                return mostrarErrorFormulario(cuerpo, '#pago-error', { message: `Escribe un abono mayor a $0 y de máximo ${dinero(x.saldo)}.`,
                    campos: { monto: `Máximo ${dinero(x.saldo)}.` } });
            }
            try {
                const pago = await Api.pagar({ pacienteId: c.pacienteId, tratamientoId: Number(form.tratamiento.value), monto,
                    metodo: form.metodo.value, usuarioId: App.usuario.id });
                toast(`Pago ${pago.folio} registrado.`);
                Recibo.mostrar(pago);
                if (App.vista === 'pagos') PagosVista.cargar();
            } catch (err) { mostrarErrorFormulario(cuerpo, '#pago-error', err); }
        };
    },
};

/** Recibo de un pago (para mostrar o tomar captura). */
const Recibo = {
    mostrar(p) {
        const cuerpo = Modal.abrir(`Recibo ${p.folio}`, `
            <div class="recibo">
                <div class="recibo__clinica"><b>Clínica Imagen</b><small>GDI · Gestión Dental Integral</small></div>
                <div class="recibo__fila"><span>Folio</span><b>${p.folio}</b></div>
                <div class="recibo__fila"><span>Fecha</span><b>${esc(Fecha.corta(p.fecha.slice(0, 10)))} ${Fecha.hora12(p.fecha.slice(11))}</b></div>
                <div class="recibo__fila"><span>Paciente</span><b>${esc(p.pacienteNombre)}</b></div>
                <div class="recibo__fila"><span>Concepto</span><b>${esc(p.concepto || '—')}</b></div>
                <div class="recibo__fila"><span>Forma de pago</span><b>${esc(p.metodo || '—')}</b></div>
                <div class="recibo__fila recibo__monto"><span>Pagó</span><b>${dinero(p.monto)}</b></div>
                <div class="recibo__fila"><span>Saldo restante</span><b>${dinero(p.saldoPendiente)}</b></div>
                ${p.usuarioNombre ? `<div class="recibo__fila"><span>Atendió</span><b>${esc(p.usuarioNombre)}</b></div>` : ''}
            </div>
            <div class="acciones-form">
                <button class="btn btn--borde" data-cerrar>Cerrar</button>
                <button class="btn btn--suave" id="recibo-cuenta">${icono('lista')}Ver cuenta</button>
            </div>`, { chico: true });
        cuerpo.querySelector('#recibo-cuenta').onclick = () => Cuenta.abrir(p.pacienteId);
    },
};
