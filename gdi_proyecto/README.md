# GDI – Gestión Dental Integral

Sistema web para **Clínica Imagen** con arquitectura de 3 capas (RNF-07):

| Capa | Tecnología | Carpeta |
|---|---|---|
| Presentación | HTML5, CSS3, JavaScript | `frontend/` |
| Negocio | Java 17 + Spring Boot (API REST) | `backend/` |
| Datos | MySQL 8 | `init.sql` |

Requerimientos cubiertos en este avance: **RF-06** (registrar y consultar citas), **RF-07** (disponibilidad de la
agenda), **RF-08** (confirmación y recordatorio por WhatsApp), una base de **RF-11/RF-12** (inicio de sesión y
opciones según el rol) y el expediente clínico con **odontograma**, **radiografías** y **módulo técnico** (fichas de
coronas, puentes y prótesis).

## Despliegue en la nube (Azure)

La interfaz corre en la laptop; el backend en la VM **vm-gdi-backend** y MySQL 8 en la VM **gdi-mysql-omegatech**
(Ubuntu, Chile Central), en la misma red virtual. MySQL solo acepta la red privada y se respalda a diario. Paso a paso
en [`deploy/azure/GUIA_AZURE.md`](deploy/azure/GUIA_AZURE.md): `sudo bash deploy/azure/instalar-mysql.sh` en la VM de
datos, `sudo bash deploy/azure/instalar-backend.sh` en la del backend, y la laptop apunta al backend en
`frontend/js/config.js`. El diagrama está en [`docs/Arquitectura_GDI.png`](docs/Arquitectura_GDI.png)
(editable en `docs/Arquitectura_GDI.drawio`).

## Cómo ejecutarlo

```bash
docker compose up --build
```

- Interfaz: http://localhost
- API: http://localhost:8080/api

Usuarios de demostración (contraseña `12345`; se cifra con BCrypt en el primer inicio de sesión):

| Correo | Rol | Puede |
|---|---|---|
| recepcion@clinica.com | Recepcionista | Agendar, reprogramar, confirmar, cancelar, registrar pacientes |
| ana@clinica.com | Odontólogo | Consultar agenda y marcar citas como completadas / inasistencia |
| admin@clinica.com | Administrador | Todo lo anterior y eliminar citas |

> Si ya habías levantado la base de datos antes, ejecuta `docker compose down -v` para que `init.sql` vuelva a
> cargarse con los datos nuevos. (Si no, Spring agrega solo la columna `duracion_minutos` con valor 30.)

Sin Docker: levanta MySQL en `localhost:3306` (usuario/contraseña `root`), ejecuta `init.sql`, corre
`./mvnw spring-boot:run` dentro de `backend/` y abre `frontend/index.html` (o con Live Server).

## Módulos

- **Agenda y citas:** lista de procedimientos y hora exacta (cualquier minuto, ej. 16:23) con los espacios libres del
  día como guía.
- **Urgencias (sobrecupo):** tipo *Urgencia* en el formulario. Se registra a la hora en que llega el paciente
  (de 10 a 60 min de duración) dentro del horario de atención, aunque el odontólogo tenga cita: el sistema avisa
  con quién se encima para que ese paciente espere unos minutos. Las urgencias no le quitan el espacio a nadie.
- **Expediente clínico** (Pacientes → *Expediente*): antecedentes y alergias, **odontograma** interactivo con
  numeración FDI y 5 caras por diente (caries, restauración, fractura, corona, endodoncia, implante, bracket, por
  extraer, ausente) y **radiografías / estudios** (JPG, PNG o PDF de hasta 10 MB).
- **Módulo técnico:** fichas de coronas, puentes, carillas y prótesis con piezas, material, color VITA, medidas en mm,
  terminación, laboratorio y fechas de toma y de entrega. Las llena el odontólogo; recepción solo las consulta.
- **Inventario:** materiales con existencia y mínimo, entradas y salidas con historial y aviso de *stock bajo*. La
  existencia nunca queda negativa.
- **Pagos:** tratamientos por cobrar, abonos (efectivo, tarjeta o transferencia), estado de cuenta, recibo con folio,
  caja del día y pacientes con saldo. Desde una cita completada se registra su cobro (una sola vez).
- **Seguridad:** el inicio de sesión entrega un token; la API rechaza peticiones sin sesión (401) y las funciones de
  otro rol (403): recepción no abre expedientes, el odontólogo no cobra, solo el administrador elimina citas.

## Reglas de negocio de la agenda

- No se pueden agendar citas en **fechas pasadas** ni en **horas que ya pasaron** (se usa la hora de la Ciudad de
  México del servidor, no la de la computadora).
- Solo se agenda dentro del **horario de atención**: lunes a viernes 09:00–19:00, sábado 09:00–14:00, domingo
  cerrado (configurable en `application.properties`, prefijo `clinica.`). La cita empieza a la hora exacta que se
  acuerde; la agenda se dibuja en renglones de 30 minutos.
- **Cada cita tiene duración** (10 min a 4 h). La interfaz sugiere la duración según el motivo (limpieza 1 h, endodoncia 1 h 30 min, etc.) y se puede ajustar.
- La cita completa debe **terminar antes del cierre** (una cita de 1 h no puede empezar a las 18:30).
- **No se permiten empalmes**: el rango completo de la cita (inicio + duración) no puede encimarse con otra cita
  activa del mismo odontólogo o del mismo paciente. Cancelar una cita libera todos sus bloques.
- Estados: `Programada → Confirmada → Completada / Inasistencia`, o `Cancelada`.
  - Confirmar o cancelar solo antes de la hora de la cita; completada o inasistencia solo después.
  - Reprogramar (cambiar fecha, hora u odontólogo) regresa la cita a `Programada` para volver a confirmarla.
  - Cancelada, completada e inasistencia son estados finales.
  - Las citas completadas no se pueden eliminar (forman parte del historial del paciente).
  - **Inasistencia libera el horario**: si el paciente no llegó, el resto de su tiempo vuelve a estar disponible
    (cancelada e inasistencia no bloquean la agenda; programada, confirmada y completada sí).

En la interfaz, la agenda lo muestra con colores: **verde** disponible, **rojo** ocupado, **gris tachado** hora
pasada, **morado** cita atendida, **ámbar** paciente que no asistió y **rayado** día cerrado. Las citas que ya
empezaron y siguen sin registrar parpadean con “Registrar asistencia”; los bloques que ocupa una cita larga aparecen con borde punteado (“continúa”).
En el formulario solo se eligen horarios en verde; en **ámbar** aparecen los que están libres pero no alcanzan
para la duración elegida.

## API REST

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/citas?desde&hasta&estado&odontologoId&pacienteId&q` | Lista y filtra citas |
| GET | `/api/citas/{id}` | Consulta una cita |
| POST | `/api/citas` | Agenda una cita (201) |
| PUT | `/api/citas/{id}` | Edita o reprograma una cita |
| PATCH | `/api/citas/{id}/estado` | Cambia el estado `{ "estado": "Confirmada", "nota": "..." }` |
| DELETE | `/api/citas/{id}` | Elimina una cita (204) |
| GET | `/api/agenda/disponibilidad?fecha&odontologoId&duracion` | Horarios del día: `DISPONIBLE`, `OCUPADO`, `PASADO`, `INSUFICIENTE` (no cabe la duración) |
| GET | `/api/agenda/resumen?desde&hasta&odontologoId` | Estado de cada día: `DISPONIBLE`, `LLENO`, `PASADO`, `CERRADO` |
| GET | `/api/agenda/configuracion` | Horario de la clínica y hora actual del servidor |
| GET / POST / PUT | `/api/pacientes`, `/api/pacientes/{id}` | Búsqueda, alta y edición de pacientes |
| GET | `/api/usuarios/odontologos` | Lista de odontólogos |
| GET / PUT | `/api/pacientes/{id}/expediente` | Expediente (antecedentes, alergias y odontograma) |
| PUT | `/api/pacientes/{id}/odontograma/{diente}` | Estado de una pieza `{ "estado": "Caries", "superficies": ["O","M"] }` |
| GET / POST | `/api/pacientes/{id}/estudios` | Lista y sube radiografías (multipart: `archivo`, `tipo`, `descripcion`) |
| GET / DELETE | `/api/estudios/{id}/archivo`, `/api/estudios/{id}` | Ver o eliminar un estudio |
| GET / POST / PUT / DELETE | `/api/fichas-tecnicas`, `/api/fichas-tecnicas/{id}` | Módulo técnico |
| GET / POST / PUT | `/api/inventario`, `/api/inventario/{id}` | Materiales (`?soloBajos=true` = stock bajo) |
| GET / POST | `/api/inventario/{id}/movimientos` | Historial y entrada/salida `{ "tipo": "Salida", "cantidad": 2 }` |
| GET | `/api/pacientes/{id}/cuenta` | Estado de cuenta: tratamientos, pagado, saldo y pagos |
| POST | `/api/pacientes/{id}/tratamientos` | Tratamiento por cobrar `{ "concepto": "Resina", "costo": 1200, "citaId": null }` |
| POST | `/api/pagos` | Abono `{ "pacienteId", "tratamientoId", "monto", "metodo": "Efectivo" }` |
| GET | `/api/pagos/saldos`, `/api/pagos/caja?desde&hasta` | Pacientes con saldo y caja del día |
| POST | `/api/auth/login`, `/api/auth/salir` | Inicio de sesión (regresa el token) y cierre de sesión |

Todas las rutas (salvo el login y `/api/agenda/configuracion`) piden el encabezado `Authorization: Bearer <token>`.

Cuerpo de `POST/PUT /api/citas`:

```json
{ "pacienteId": 1, "odontologoId": 1, "fecha": "2026-10-20", "hora": "10:30", "duracionMinutos": 60, "motivo": "Limpieza dental", "notasRecepcion": "", "urgente": false }
```

Los errores regresan JSON uniforme con el código HTTP correspondiente (400 datos inválidos, 404 no encontrado,
409 horario ocupado, 422 regla de negocio):

```json
{ "status": 409, "mensaje": "El horario 10:30 del 2026-10-20 ya está ocupado…", "campos": null }
```

## Pruebas

```bash
cd backend && ./mvnw test
```

Son 28 pruebas con H2 en memoria y un reloj fijo: horario, empalmes, hora exacta, estados, urgencias, odontograma,
fichas técnicas, radiografías, inventario, pagos y seguridad por rol.

## Pendiente para siguientes entregas

- Envío automático de recordatorios (hoy se abre WhatsApp con el mensaje ya redactado).
