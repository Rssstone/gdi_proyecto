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
            const c = await Api.cuenta(pacienteId);
            cuerpo.innerHTML = `
                <div class="cuenta__cabecera">
                    <div><h4>${esc(c.pacienteNombre)}</h4><small>${esc(c.telefono || '')}</small></div>
                    <div class="cuenta__resumen">
                        <div><small>Total cobrado</small><b>${dinero(c.totalCargos)}</b></div>
                        <div><small>Pagado</small><b class="texto-verde">${dinero(c.totalPagado)}</b></div>
                        <div><small>Saldo</small><b class="${Number(c.saldo) > 0 ? 'texto-rojo' : 'texto-verde'}">${dinero(c.saldo)}</b></div>
                    </div>
                </div>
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
                        <label class="campo"><span class="campo__etiqueta">Nuevo tratamiento por cobrar</span>
                            <input type="text" name="concepto" maxlength="255" placeholder="Ej. Limpieza dental">
                            <span class="campo__error" data-error="concepto"></span></label>
                        <label class="campo"><span class="campo__etiqueta">Costo</span>
                            <input type="number" name="costo" min="1" step="0.01" placeholder="0.00">
                            <span class="campo__error" data-error="costo"></span></label>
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
            const form = cuerpo.querySelector('#form-tratamiento');
            if (form) {
                if (cita) { form.concepto.value = cita.motivo || ''; form.costo.focus(); }
                form.onsubmit = async e => {
                    e.preventDefault();
                    try {
                        await Api.agregarTratamiento(pacienteId, {
                            concepto: form.concepto.value.trim(), costo: form.costo.value === '' ? null : Number(form.costo.value),
                            citaId: cita?.id ?? null, fecha: cita?.fecha ?? null,
                        });
                        toast('Tratamiento agregado a la cuenta.');
                        this.abrir(pacienteId);
                    } catch (err) { mostrarErrorFormulario(cuerpo, '#trat-error', err); }
                };
            }
        } catch (err) { cuerpo.innerHTML = `<p class="error-form">${esc(err.message)}</p>`; }
    },

    cobrar(c, t) {
        const cuerpo = Modal.abrir(`Cobrar · ${t.concepto}`, `
            <form novalidate>
                <p class="error-form" id="pago-error" hidden></p>
                <p class="aviso aviso--info">${esc(c.pacienteNombre)} · costo ${dinero(t.costo)} · pagado ${dinero(t.pagado)} · <b>debe ${dinero(t.saldo)}</b></p>
                <div class="fila-campos">
                    <label class="campo"><span class="campo__etiqueta">Monto <b class="req">*</b></span>
                        <input type="number" name="monto" min="0.01" step="0.01" max="${t.saldo}" value="${t.saldo}">
                        <span class="campo__error" data-error="monto"></span></label>
                    <label class="campo"><span class="campo__etiqueta">Forma de pago <b class="req">*</b></span>
                        <select name="metodo">${METODOS.map(m => `<option>${m}</option>`).join('')}</select></label>
                </div>
                <div class="acciones-form">
                    <button type="button" class="btn btn--borde" id="pago-volver">Volver</button>
                    <button type="submit" class="btn btn--verde">${icono('check')}Registrar pago</button>
                </div>
            </form>`, { chico: true });
        cuerpo.querySelector('#pago-volver').onclick = () => this.abrir(c.pacienteId);
        const form = cuerpo.querySelector('form');
        form.onsubmit = async e => {
            e.preventDefault();
            try {
                const pago = await Api.pagar({ pacienteId: c.pacienteId, tratamientoId: t.id, monto: Number(form.monto.value),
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
