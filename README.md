# Tipografía Típica de Santander

Backend REST para el catálogo de tipografías, desarrollado con Java, Spring Boot, Spring Data JPA y PostgreSQL.

## Requisitos

- JDK 21 o compatible con la versión configurada en `pom.xml`.
- PostgreSQL accesible desde la aplicación.
- Maven Wrapper incluido en el proyecto (`mvnw.cmd` en Windows y `mvnw` en Linux/macOS).

## Ejecutar localmente

La configuración activa de `src/main/resources/application.properties` conecta con PostgreSQL en `localhost:5432`, base `tipografia_tipica_santander`, usuario `juan_admin`, y valida que las tablas ya existan (`spring.jpa.hibernate.ddl-auto=validate`). La contraseña se lee de `DB_PASSWORD`; la aplicación escucha en el puerto 8080. Para el arranque completo, incluidos JWT, Supabase y Python, consulta la sección `Arrancar el backend en PowerShell`.

En PowerShell, desde la carpeta del proyecto:

```powershell
$env:DB_PASSWORD = Read-Host "Contraseña de PostgreSQL para juan_admin"
$env:JWT_SECRET = Read-Host "JWT_SECRET nuevo (mínimo 32 bytes)"
$env:SUPABASE_SECRET_KEY = Read-Host "Secret key de Supabase"
.\mvnw.cmd spring-boot:run
```

En Linux o macOS:

```bash
export DB_PASSWORD='contraseña_local'
export JWT_SECRET='secreto_local_de_al_menos_32_bytes'
export SUPABASE_SECRET_KEY='secret_key_de_supabase'
./mvnw spring-boot:run
```

No incluyas credenciales reales en commits ni en documentación. `application-example.properties` documenta la configuración por variables de entorno.

## Configuración local

El backend usa Supabase Storage (bucket privado `fuentes-tipograficas` para fuentes completas y bucket público `fuentes-previews` para previews). La clave secreta se lee exclusivamente desde la variable de entorno `SUPABASE_SECRET_KEY`; nunca se guarda en el repositorio.

Define la variable en la misma terminal antes de arrancar la aplicación. Usa tu Secret key real (formato `sb_secret_...`); el placeholder `sb_secret_xxx` solo es un ejemplo:

PowerShell:

```powershell
$env:SUPABASE_SECRET_KEY="sb_secret_xxx"
.\mvnw.cmd spring-boot:run
```

Linux o macOS:

```bash
export SUPABASE_SECRET_KEY=sb_secret_xxx
./mvnw spring-boot:run
```

Si `SUPABASE_SECRET_KEY` no está definida, la aplicación falla al arrancar con un error de validación que indica la propiedad faltante. No agregues la publishable key ni claves reales a archivos versionados; `.gitignore` ya excluye `.env`, `application-local.properties` y `application-secret.properties`.

## Requisitos implementados

Cada requisito se desarrolla con su spec en `docs/specs/` (primero la spec, luego las pruebas y luego el código). Esta sección resume qué hace cada uno, sus rutas, los scripts de base de datos y la configuración que necesita.

| Requisito | Estado | Spec |
|---|---|---|
| RF-02 · Autenticación y bloqueo por intentos fallidos | En `develop` | [RF-02](docs/specs/RF-02-autenticacion-bloqueo.md) |
| RF-03 · Recuperación de contraseña por correo | En `develop` | [RF-03](docs/specs/RF-03-recuperacion-password.md) |
| RF-04 · Edición de perfil y ubicación | En `develop` | [RF-04](docs/specs/RF-04-edicion-perfil-cliente.md) |
| RF-05 · Foto de perfil | En `develop` | [RF-05](docs/specs/RF-05-foto-perfil.md) |
| RF-06 · Cierre de sesión por inactividad | En `develop` | [RF-06](docs/specs/RF-06-cierre-inactividad.md) |
| RF-07 · Listado, búsqueda y filtrado de fuentes | En `develop` | [RF-07](docs/specs/RF-07-catalogo-fuentes.md) |
| RF-09 · Detalle de fuente y opciones comerciales | En `develop` | [RF-09](docs/specs/RF-09-detalle-fuente.md) |
| RF-10 · Perfil público del artista | En `develop` | [RF-10](docs/specs/RF-10-perfil-artista.md) |
| RF-12 a RF-15 · Carrito de compras | En `develop` | [RF-12-15](docs/specs/RF-12-15-carrito.md) |
| Fuentes gratuitas | En `develop` | [Fuentes gratuitas](docs/specs/fuentes-gratuitas.md) |
| Cambio de precios de una fuente | En `develop` | [Precios](docs/specs/precios-fuentes.md) |
| RF-16 · Pagos externos seguros | En `develop` | [RF-16](docs/specs/RF-16-pagos.md) |
| RF-17 · Registro y estado de la compra | En `develop` | [RF-17](docs/specs/RF-17-estado-compra.md) · [auditoría](docs/auditorias/RF-17-estado-compra.md) |
| RF-19 · Cupones y promociones | En `develop` | [RF-19](docs/specs/RF-19-cupones.md) |
| RF-23 a RF-25 · Mis fuentes, descargas y auditoría | En `feature/backMisFuentesRF23` | [RF-23-25](docs/specs/RF-23-25-mis-fuentes.md) |
| RNF-01 · Tratamiento de datos personales | En `develop` | [RNF-01](docs/specs/RNF-01-tratamiento-datos.md) |
| Registro, usuarios y administración de tipografías | En `develop` (anteriores a las specs) | — |

### RF-02 · Autenticación y bloqueo por intentos fallidos

- Inicio de sesión con usuario y contraseña; responde un token de acceso JWT de **15 min** y un token de renovación que rota en cada uso y dura como máximo **12 horas** (RF-06).
- **Cerrar sesión invalida el token de acceso de inmediato**: cada token lleva el id de su sesión (`sid`) y se comprueba en cada petición.
- **Bloqueo:** el 5.º fallo seguido bloquea la cuenta 1 minuto; al vencer, el contador vuelve a 0.
- **Contra ataques:** mensaje único "Usuario o contraseña incorrectos." (no revela qué usuarios existen), máximo 20 fallos por IP en 15 min (429), contador con bloqueo de fila, y cierre de todas las sesiones al cambiar la contraseña, al restablecerla o al ser bloqueado por un administrador. Reutilizar un token de renovación ya usado cierra todas las sesiones.

| Método | Ruta | Descripción |
|---|---|---|
| POST | `/api/auth/login` | `{username, password}` → tokens |
| POST | `/api/auth/refresh` | `{refreshToken}` → tokens nuevos |
| POST | `/api/auth/logout` | `{refreshToken}` → cierra esa sesión (204) |
| POST | `/api/auth/logout-all` | Cierra todas las sesiones del usuario autenticado (204) |

Configuración: `JWT_SECRET` (obligatoria, mínimo 32 bytes), `JWT_ACCESS_MINUTES`, `JWT_REFRESH_HOURS`, `AUTH_MAX_FAILED_ATTEMPTS`, `AUTH_LOCK_MINUTES`, `AUTH_IP_MAX_FAILURES`, `AUTH_IP_WINDOW_MINUTES`. Script: `sesion_token_postgresql.sql`. Detrás de un proxy, configura `server.forward-headers-strategy=native` para que el límite por IP use la IP real.

### RF-03 · Recuperación de contraseña

- "¿Olvidaste tu contraseña?" envía un enlace al correo, válido **10 minutos** y de un solo uso. La respuesta es la misma exista o no el correo.
- Límite de 3 solicitudes por correo cada 15 minutos. Al restablecer la contraseña se cierran todas las sesiones.
- El correo usa la plantilla de la marca con el logo incrustado.

| Método | Ruta | Descripción |
|---|---|---|
| POST | `/api/auth/password/olvido` | `{email}` → envía el enlace |
| POST | `/api/auth/password/validar` | `{token}` → comprueba que siga vigente |
| POST | `/api/auth/password/restablecer` | `{token, passwordNueva}` → cambia la contraseña |

Configuración: `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS`, `MAIL_FROM`, `FRONTEND_URL`, `AUTH_RESET_TOKEN_MINUTES`. Para Gmail se usa una **contraseña de aplicación** (requiere verificación en dos pasos). Script: `password_reset_token_postgresql.sql`.

### RF-04 · Edición de perfil y ubicación

- El cliente consulta y edita su perfil (nombre, apellidos, correo, tipo de cliente, teléfono y ubicación) con **edición parcial**: solo cambia lo que envía.
- Cambiar el correo exige la contraseña actual, valida que nadie más lo use (409) y avisa al correo anterior.
- Países, departamentos y ciudades vienen de la API **CountryStateCity**, con caché de 24 h. Al guardar, la ubicación elegida se registra en las tablas `pais`, `departamento` y `ciudad` (reutiliza las filas que ya existían).
- El registro público exige la ubicación y acepta el tipo de cliente.

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/usuarios/me` | Perfil del usuario autenticado |
| PATCH (o PUT) | `/api/usuarios/me` | Edición parcial del perfil |
| GET | `/api/ubicaciones/paises` | Lista de países (pública) |
| GET | `/api/ubicaciones/paises/{iso2}/departamentos` | Departamentos de un país |
| GET | `/api/ubicaciones/paises/{iso2}/departamentos/{iso}/ciudades` | Ciudades de un departamento |

Configuración: `CSC_API_KEY` (clave de CountryStateCity). Script: `ubicacion_externa_postgresql.sql`.

### RF-05 · Foto de perfil

- El usuario sube, cambia o quita su foto. Se valida por contenido (solo JPEG o PNG reales), máximo 2 MB y 6000 px por lado.
- Se vuelve a guardar a 256×256, lo que elimina los metadatos (EXIF, GPS). Se guarda con un nombre aleatorio en el bucket público `avatares-usuarios`; la foto anterior se borra después de guardar.
- Las respuestas de usuario incluyen `fotoUrl`.

| Método | Ruta | Descripción |
|---|---|---|
| PUT | `/api/usuarios/me/foto` | Multipart, campo `foto` → sube o reemplaza |
| DELETE | `/api/usuarios/me/foto` | Quita la foto |

Configuración: bucket `avatares-usuarios` en Supabase (público, 2 MB, `image/jpeg` e `image/png`, sin políticas de escritura). Usa la misma `SUPABASE_SECRET_KEY`. Script: `foto_perfil_postgresql.sql`.

### RF-06 · Cierre de sesión por inactividad

- Cada sesión guarda su **última actividad**, que cada petición autenticada actualiza (como mucho una escritura por minuto).
- Tras **15 minutos** sin actividad (más 30 s de margen), el token de acceso deja de valer aunque no haya vencido, y la renovación cierra la sesión con 401 "Tu sesión se cerró por inactividad. Inicia sesión de nuevo."
- El token de renovación dura como máximo **12 horas**: pasado ese tiempo hay que iniciar sesión aunque se haya estado activo.

| Método | Ruta | Descripción |
|---|---|---|
| POST | `/api/auth/actividad` | Autenticado; registra actividad sin rotar tokens (204). El frontend lo usa cuando el usuario lee o hace scroll sin hacer peticiones |

Configuración: `AUTH_IDLE_MINUTES` (15) y `JWT_REFRESH_HOURS` (12). Script: `inactividad_postgresql.sql`. El login y la renovación devuelven `inactividadMinutos` para que el frontend avise y cierre con el mismo tiempo. Para probarlo sin esperar, usa `app.auth.idle-minutes=2` en `application-local.properties` (aviso al minuto, cierre a los 2).

### RNF-01 · Tratamiento de datos personales

- Cumple la Ley 1581 de 2012: el registro público exige `aceptaTratamiento: true` (400 si falta). Las promociones (`MARKETING`) se activan después desde Configuración.
- Cada aceptación o revocación queda como **prueba** en la tabla `consentimiento` (usuario, tipo, versión de la política, fecha, IP y navegador); las filas nunca se modifican.
- Si el usuario no aceptó la versión vigente (cuentas anteriores, creadas por un administrador o tras un cambio de política), `GET /api/usuarios/me/privacidad` responde `requiereAceptar: true`.
- **Derechos del titular:** descargar sus datos en JSON, activar o quitar las promociones y eliminar la cuenta con su contraseña. Sin compras ni descargas la cuenta se borra; con ellas se **anonimiza** y se conservan las compras.

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| GET | `/api/privacidad/politica` | Público | `{version, vigenteDesde}` |
| GET | `/api/usuarios/me/privacidad` | Autenticado | Versión vigente y aceptada, `requiereAceptar`, marketing e historial |
| POST | `/api/usuarios/me/consentimiento` | Autenticado | `{version}`; otra versión distinta de la vigente → 409 |
| PUT | `/api/usuarios/me/marketing` | Autenticado | `{acepta}` |
| GET | `/api/usuarios/me/datos` | Autenticado | Descarga `mis-datos.json` |
| DELETE | `/api/usuarios/me` | Autenticado | `{password}` → elimina o anonimiza (204) |

Configuración: `POLITICA_VERSION` (1.0) y `POLITICA_VIGENTE_DESDE`. Al cambiar el texto de la política, cambia la versión aquí y en `src/app/features/legal/politica.ts` del frontend. Script: `tratamiento_datos_postgresql.sql`.

### Registro y gestión de usuarios

- **Registro público** de clientes: nombre, apellidos (obligatorios para Persona), username, correo, contraseña (mínimo 8 caracteres con letra y número), teléfono, tipo de cliente y ubicación. Username y correo deben ser únicos (409). La contraseña se guarda cifrada con BCrypt.
- Un administrador autenticado puede crear usuarios con otro rol y sin ubicación.
- El usuario autenticado puede cambiar su contraseña indicando la actual (cierra sus demás sesiones).
- **Administración** (solo `ADMIN`): listar, consultar, editar, cambiar contraseña, bloquear o desbloquear (bloquear cierra sus sesiones) y eliminar usuarios (también borra su foto).

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| POST | `/api/usuarios` | Público | Registro (201); exige `aceptaTratamiento` (RNF-01) |
| PUT | `/api/usuarios/me/password` | Autenticado | `{passwordActual, passwordNueva}` (204) |
| GET | `/api/usuarios?page=&size=` | ADMIN | Lista paginada |
| GET | `/api/usuarios/{id}` | ADMIN | Consulta |
| PUT | `/api/usuarios/{id}` | ADMIN | Edita |
| PUT | `/api/usuarios/{id}/password` | ADMIN | Cambia la contraseña |
| PUT | `/api/usuarios/{id}/bloqueo?bloqueado=true\|false` | ADMIN | Bloquea o desbloquea (204) |
| DELETE | `/api/usuarios/{id}` | ADMIN | Elimina (204) |

### RF-07 · Listado, búsqueda y filtrado de fuentes

- Solo fuentes **publicadas** (con artista y categoría activos y vista previa), máximo **12 por página**; la paginación y el conteo se hacen en la base de datos.
- **Búsqueda** por nombre sin distinguir mayúsculas ni tildes ("arbol" encuentra "Árbol").
- **Filtros combinables** con la búsqueda: categoría, artista y rango de precio. El precio se compara con el "Desde" de la tarjeta (la variante más barata) e incluye ambos extremos. Precio negativo o mínimo mayor que el máximo → 400.
- Sin coincidencias responde 200 con lista vacía.

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| GET | `/api/catalogo/tipografias?q=&categoriaId=&artistaId=&precioMin=&precioMax=&page=0&size=12` | Autenticado | Listado filtrado |
| GET | `/api/catalogo/filtros` | Autenticado | Categorías y artistas con fuentes publicadas, y precio mínimo y máximo |

### RF-09 · Detalle de fuente y opciones comerciales

- Ficha de una fuente visible en el catálogo (si no lo es, 404): descripción, categoría, artista (país y biografía) y licencias activas con su precio extra.
- **Pesos disponibles:** los que tienen al menos un archivo `DISPONIBLE`, con precio, formatos y la URL de la vista previa (`woff2` en el bucket público `fuentes-previews`).
- **Familia completa:** con 2 o más pesos y `precioFamilia`, devuelve la suma de los pesos, el ahorro y su porcentaje, calculados en el servidor.

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| GET | `/api/catalogo/tipografias/{slug}` | Autenticado | Ficha con pesos, familia, licencias y artista |

### RF-10 · Perfil público del artista

- **Perfil:** nombre, país, biografía y foto de un artista activo (si está inactivo o no existe, 404). Sus fuentes se piden al catálogo con `artistaId`; cada fuente del listado incluye ahora ese dato para enlazar al perfil.
- **Administración:** listado paginado, los recién agregados primero, con búsqueda sin tildes y cantidad de fuentes; crear, editar, activar y desactivar. Desactivar oculta el perfil y sus fuentes del catálogo, sin borrar nada.
- **Foto:** opcional, JPEG o PNG verificado por su contenido, máximo 2 MB. Se guarda a 512×512 sin metadatos y con nombre aleatorio. Va en la misma petición que los datos: si no se puede guardar, no cambia nada. La foto anterior se borra después de confirmar.

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| GET | `/api/catalogo/artistas/{id}` | Autenticado | Perfil público |
| GET | `/api/admin/artistas/listado?q=&page=0&size=10` | `ADMIN` | Listado |
| GET | `/api/admin/artistas/{id}` | `ADMIN` | Datos para editar |
| POST | `/api/admin/artistas` | `ADMIN` | Multipart: `nombre`, `pais`, `biografia`, `foto` (201) |
| PUT | `/api/admin/artistas/{id}` | `ADMIN` | Igual; `quitarFoto=true` quita la foto |
| PATCH | `/api/admin/artistas/{id}/estado` | `ADMIN` | `{estado: ACTIVO\|INACTIVO}` |

Configuración: bucket `fotos-artistas` en Supabase (público, 2 MB, `image/jpeg` e `image/png` —no `image/jpg`, que no es un tipo válido—, sin políticas de escritura; se puede cambiar con `supabase.bucket-artistas`). Usa la misma `SUPABASE_SECRET_KEY`. No necesita script de base de datos.

### RF-12 a RF-15 · Carrito de compras

- **Ítems (RF-12):** pesos sueltos o familias completas, cada uno con su licencia. El carrito se guarda por cliente en la base de datos, así que se conserva al cerrar sesión.
- **Sin duplicados (RF-13):** agregar la familia elimina en la misma transacción los pesos sueltos de esa fuente. Con la familia en el carrito, agregar uno de sus pesos responde 409. Si los pesos sueltos llegan a ser todos, se convierten en la familia (salvo que cueste más).
- **Sugerencia (RF-14):** si los precios de los pesos de una fuente suman igual o más que su familia, la respuesta trae la sugerencia con el ahorro.
- **Totales (RF-15):** se calculan en cada respuesta con los precios vigentes. El carrito no guarda precios y la API ignora los que se envíen. La licencia se cobra una vez por peso o una vez por familia. Los precios que registra el administrador deben ser de al menos 0.01 y tener máximo 2 decimales. Auditoría: [RF-15](docs/auditorias/RF-15-totales-servidor.md).
- Lo que deja de venderse sigue en el carrito con un `aviso` y no suma.

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| GET | `/api/carrito` | `CLIENTE` | Carrito, sugerencias, resumen y licencias |
| POST | `/api/carrito/items` | `CLIENTE` | `{tipografiaId, licenciaId, varianteIds}` o `{tipografiaId, licenciaId, familia: true}` |
| PATCH | `/api/carrito/items/{id}` | `CLIENTE` | `{licenciaId}` |
| DELETE | `/api/carrito/items/{id}` | `CLIENTE` | Quita el ítem |

Scripts: `carrito_postgresql.sql` (sin él, la aplicación no arranca: `missing table [carrito_item]`) y `precios_validos_postgresql.sql` (impide precios en cero o negativos).

### RF-16 · Pagos externos seguros

- **Pasarela:** Wompi. El cliente paga con tarjeta, PSE o Nequi en `checkout.wompi.co`; la plataforma nunca recibe ni guarda datos de tarjetas, solo la referencia y el id de la transacción.
- **Importe:** se recalcula al crear la compra y va firmado, así que no se puede cambiar en el navegador.
- **Confirmación:** el webhook exige una firma válida, y el resultado se consulta siempre a Wompi. Solo queda `PAGADA` si coinciden importe y moneda.
- Lo gratuito (total $0) queda `PAGADA` sin pasar por la pasarela.

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| POST | `/api/compras` | `CLIENTE` | `{total}` mostrado; crea la compra y devuelve `urlPago` |
| POST | `/api/compras/confirmar` | `CLIENTE` | `{transaccionId}` al volver de Wompi |
| GET | `/api/compras/{id}` | `CLIENTE` | Compra propia |
| POST | `/api/pagos/wompi/eventos` | Público, con firma | Webhook |
| GET | `/api/pagos/wompi/regreso` | Público | Solo desarrollo: redirige a `/carrito/resultado` |

**Configuración:** en el panel de Wompi, sección Desarrolladores, copia las cuatro claves del ambiente de prueba a `application-local.properties` (o a las variables `WOMPI_PUBLIC_KEY`, `WOMPI_PRIVATE_KEY`, `WOMPI_INTEGRITY_SECRET` y `WOMPI_EVENTS_SECRET`):

```properties
app.wompi.public-key=pub_test_...
app.wompi.private-key=prv_test_...
app.wompi.integrity-secret=test_integrity_...
app.wompi.events-secret=test_events_...
```

El ambiente (prueba o producción) sale del prefijo de las claves; si se mezclan, la aplicación no arranca. Sin claves, pagar responde 503. Registra la URL de eventos `https://<tu-dominio>/api/pagos/wompi/eventos`. En local Wompi no puede llegar a tu equipo, pero la compra se confirma igual cuando el cliente vuelve a la página. Wompi rechaza con 403 las direcciones de regreso con `localhost`, así que en local se vuelve por `localtest.me` (un dominio público que apunta a tu propio equipo) y el backend redirige a la tienda. Con un dominio publicado en `FRONTEND_URL` se vuelve directamente. Datos de prueba: [documentación de Wompi](https://docs.wompi.co/docs/colombia/datos-de-prueba-en-sandbox/).

Script: `pagos_postgresql.sql`. Sin él, la aplicación no arranca (`missing column [transaccion_id]`).

### RF-17 · Registro y estado de la compra

- Toda compra empieza `PENDIENTE` y pasa a `PAGADA`, `FALLIDA` o `CANCELADA` según Wompi. Las gratuitas pasan a `PAGADA` en la misma transacción.
- **Historial:** `compra_evento` guarda cada cambio, los intentos rechazados y los pagos dobles o con otro importe. La base de datos impide modificarlo o borrarlo.
- **Pagos sin aviso:** cada 5 minutos (`app.wompi.revision-ms`), y antes de iniciar otra compra, se buscan en Wompi los pagos de las compras pendientes. Las que no tienen ninguno se cancelan 1 hora después de crearse.

Para ver la historia de una compra: `SELECT * FROM compra_evento WHERE compra_id = 1 ORDER BY evento_id;`

Script: `compra_evento_postgresql.sql`. Sin él, la aplicación no arranca (`missing table [compra_evento]`).

### RF-19 · Cupones y promociones

- Un cupón descuenta un porcentaje o un valor fijo, sobre todo el carrito o sobre fuentes elegidas. Se aplica a fuente y licencia, uno por carrito.
- **Validación:** vigencia (hora de Colombia), usos en total y por cliente, y productos. Se repite en cada cálculo del carrito y al crear la compra; si dejó de servir, el carrito lo avisa y no descuenta.
- **Último uso:** el cupón se bloquea al crear la compra, así que dos clientes no pueden tomarlo a la vez. Tras 10 códigos no válidos en 15 minutos se responde 429.
- **Reparto:** 60 % artista y 40 % casa, sobre lo cobrado. Las ventas anteriores conservan su porcentaje.

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| POST | `/api/carrito/cupon` | `CLIENTE` | `{codigo}`; devuelve el carrito recalculado |
| DELETE | `/api/carrito/cupon` | `CLIENTE` | Quita el cupón |
| GET | `/api/admin/cupones?q=&page=0&size=10` | `ADMIN` | Listado con usos y situación |
| POST | `/api/admin/cupones` | `ADMIN` | `{codigo, tipo, valor, inicio, fin, limiteTotal, limitePorCliente, tipografiaIds}` (201) |
| PUT | `/api/admin/cupones/{id}` | `ADMIN` | Igual; el código no se puede cambiar |
| PATCH | `/api/admin/cupones/{id}/estado` | `ADMIN` | `{activo}` |

Script: `cupones_postgresql.sql`. Sin él, la aplicación no arranca (`missing table [carrito_cupon]`).

### RF-23 a RF-25 · Mis fuentes, descargas y auditoría

- **Pesos vendidos:** al crear una compra se guardan los pesos exactos de cada producto (`detalle_compra_peso`). Una familia no recibe los que se agreguen después.
- **Permiso en cada descarga:** la compra debe ser del cliente (404) y estar pagada (403), y el archivo debe pertenecer a un peso comprado (403). Si el pago se anula, se bloquea.
- **Entrega:** los archivos salen por el servidor, sueltos o en ZIP; no hay enlaces al almacenamiento. Máximo 30 descargas por cliente cada 10 minutos (429).
- **Auditoría (RF-25):** cada archivo queda en `descarga` con usuario, compra, fecha y hora, e IP. Si no se puede registrar, no se entrega. La base de datos impide modificarla o borrarla. Detrás de un proxy, configura `server.forward-headers-strategy=native` para guardar la IP real.

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| GET | `/api/mis-fuentes` | `CLIENTE` | Compras pagadas con sus fuentes, pesos y archivos |
| GET | `/api/mis-fuentes/{detalleId}/descarga?archivo={id}` | `CLIENTE` | Un archivo; sin `archivo`, todo en ZIP |

Para consultar la auditoría:

```sql
SELECT d.fecha, u.username, t.nombre, p.nombre AS peso, v.estilo, f.formato, d.ip, dc.compra_id
FROM descarga d JOIN usuario u USING (usuario_id) JOIN font_file f USING (file_id) JOIN variante v USING (variante_id)
JOIN peso p USING (peso_id) JOIN tipografia t ON t.tipografia_id = v.tipografia_id JOIN detalle_compra dc ON dc.detalle_id = d.detalle_id
ORDER BY d.fecha DESC LIMIT 50;
```

Script: `mis_fuentes_postgresql.sql`. Completa las ventas anteriores. Sin él, la aplicación no arranca (`missing table [detalle_compra_peso]`).

### Administración de tipografías

- Crear tipografías, listarlas con búsqueda (las recién agregadas primero, igual que en el catálogo), ver su detalle y publicarlas u ocultarlas.
- **Subida de variantes:** varios archivos a la vez (TTF, OTF, WOFF o WOFF2, máximo 10 MB cada uno). El formato se valida por su contenido y debe coincidir con la extensión; las fuentes variables no se aceptan (se suben instancias estáticas). El archivo completo va al bucket privado `fuentes-tipograficas` y se genera una vista previa `woff2` en `fuentes-previews` (ver "Conversión de previews").

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/admin/tipografias?q=&page=0&size=10` | Listado |
| GET | `/api/admin/tipografias/{id}` | Detalle |
| POST | `/api/admin/tipografias` | Crea `{nombre, descripcion, artistaId, categoriaId, precioFamilia, gratuita}` (201) |
| PATCH | `/api/admin/tipografias/{id}/gratuita` | `{gratuita, precio, precioFamilia}`. Los precios solo se usan al quitar la marca |
| PATCH | `/api/admin/tipografias/{id}/estado` | `{estado: PUBLICADA\|OCULTA}` |
| PUT | `/api/admin/tipografias/{id}/precios` | `{pesos: [{id, precio}], precioFamilia}`. Solo los pesos que cambian; familia nula = no se vende completa. Spec: [precios](docs/specs/precios-fuentes.md) |
| POST | `/api/admin/tipografias/{id}/variantes` | Multipart: `files` (uno o más), `precio` (no hace falta si es gratuita), `precios` opcional |
| GET | `/api/admin/artistas` | Artistas para los formularios |
| GET | `/api/admin/categorias` | Categorías para los formularios |

**Fuentes gratuitas:** la marca `gratuita` deja en 0 el precio base de la fuente y el cliente solo paga el extra de la licencia si no elige la personal. Sus pesos pueden quedar sin precio; un precio 0 se sigue rechazando. Script: `fuentes_gratuitas_postgresql.sql`. Sin él, la aplicación no arranca (`missing column [gratuita]`).

Los CRUD básicos de tipografías (`/api/tipografias`) y artistas (`/api/artistas`) se describen en "API disponible". La lectura es pública y la escritura exige `ADMIN`.

### Errores

Los errores de la API responden `{"status": <código>, "mensaje": "<texto>"}`. Los errores de autenticación y permisos del filtro de seguridad responden 401 o 403 con `message`.

## Scripts de base de datos

Como Hibernate solo valida el esquema, cada requisito que cambia tablas trae un script en `src/main/resources/db/`. Ejecútalos una vez, en este orden, antes de arrancar con una base nueva (todos se pueden repetir sin dañar datos, salvo `normalizar_tipos_postgresql.sql`, que debes revisar antes):

| Orden | Script | Requisito |
|---|---|---|
| 1 | `usuario_auth_postgresql.sql` | Usuarios y tokens de renovación |
| 2 | `permitir_tipo_cliente_nulo_postgresql.sql` | Tipo de cliente opcional |
| 3 | `password_reset_token_postgresql.sql` | RF-03 |
| 4 | `ubicacion_externa_postgresql.sql` | RF-04 |
| 5 | `foto_perfil_postgresql.sql` | RF-05 |
| 6 | `sesion_token_postgresql.sql` | RF-02 |
| 7 | `inactividad_postgresql.sql` | RF-06 |
| 8 | `tratamiento_datos_postgresql.sql` | RNF-01 |
| 9 | `carrito_postgresql.sql` | RF-12 a RF-15 |
| 10 | `precios_validos_postgresql.sql` | RF-15 |
| 11 | `fuentes_gratuitas_postgresql.sql` | Fuentes gratuitas |
| 12 | `pagos_postgresql.sql` | RF-16 |
| 13 | `compra_evento_postgresql.sql` | RF-17 |
| 14 | `cupones_postgresql.sql` | RF-19 |
| 15 | `mis_fuentes_postgresql.sql` | RF-24 y RF-25 |

```powershell
psql -U juan_admin -d tipografia_tipica_santander -f src/main/resources/db/carrito_postgresql.sql
```

## Claves locales

Las claves nunca van en archivos versionados. Ponlas en `src/main/resources/application-local.properties` (ignorado por Git) o como variables de entorno: `DB_PASSWORD`, `JWT_SECRET`, `SUPABASE_SECRET_KEY`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `CSC_API_KEY` y las cuatro `WOMPI_*` (RF-16).

## Arquitectura

El backend es un monolito organizado por dominio. Cada módulo sigue el flujo HTTP → DTO y validación → servicio transaccional → repositorios JPA.

```text
com.miproyecto.backend
├── artista/       CRUD, administración, foto y perfil público de artistas (RF-10)
├── auth/          login, tokens, sesiones, bloqueo y recuperación de contraseña (RF-02, RF-03)
├── carrito/       carrito del cliente y cálculo de totales (RF-12 a RF-15)
├── categoria/     categorías de tipografías
├── ciudad/ departamento/ pais/   ubicación local (RF-04)
├── compra/        compras, pago con Wompi y webhook (RF-16)
├── cupon/         cupones de descuento (RF-19)
├── descarga/      "Mis fuentes" y descargas protegidas (RF-23 a RF-25)
├── licencia/      tipos de licencia
├── config/        seguridad, CORS, caché, errores y propiedades de Supabase
├── notificacion/  envío de correos con plantillas de la marca (RF-03, RF-04)
├── peso/          pesos tipográficos
├── storage/       cliente de Supabase Storage
├── tipografia/    catálogo, administración y subida de variantes
├── ubicacion/     integración con CountryStateCity (RF-04)
└── usuario/       registro, perfil, foto (RF-05) y administración de usuarios
```

Las variantes y archivos de fuentes son entidades del dominio de tipografías. El detalle de compra pertenece a `compra`.

## API disponible

Base URL: `http://localhost:8080`

### Tipografías

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/tipografias` | Lista tipografías |
| GET | `/api/tipografias/{id}` | Consulta por ID |
| POST | `/api/tipografias` | Crea una tipografía (201) |
| PUT | `/api/tipografias/{id}` | Actualiza una tipografía |
| DELETE | `/api/tipografias/{id}` | Elimina una tipografía (204) |

Cuerpo de ejemplo para `POST` y `PUT`:

```json
{
  "nombre": "Santander Serif",
  "slug": "santander-serif",
  "descripcion": "Serif elegante",
  "imagenPreview": "previews/santander-serif.png",
  "precioFamilia": 48000.00,
  "categoriaId": 1,
  "artistaId": 1,
  "estado": "OCULTA"
}
```

`nombre` y `slug` son obligatorios. `categoriaId` y `artistaId` deben identificar registros existentes. `precioFamilia` es opcional y, si se envía, debe ser mayor que cero. `estado` acepta `PUBLICADA` u `OCULTA`; si se omite, se usa `OCULTA`.

### Artistas

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/artistas` | Lista artistas activos |
| GET | `/api/artistas/{id}` | Consulta un artista activo por ID |
| POST | `/api/artistas` | Crea un artista (201) |
| PUT | `/api/artistas/{id}` | Actualiza un artista |
| DELETE | `/api/artistas/{id}` | Elimina un artista (204) |

Cuerpo de ejemplo para `POST` y `PUT`:

```json
{
  "nombre": "Ana Gómez",
  "pais": "Colombia",
  "biografia": "Diseñadora tipográfica.",
  "fotoUrl": "https://ejemplo.com/ana-gomez.jpg",
  "estado": "ACTIVO"
}
```

`nombre` y `pais` son obligatorios. `estado` acepta `ACTIVO` o `INACTIVO` y, si se omite, se usa `ACTIVO`. No se puede eliminar un artista que tenga tipografías asociadas (409). Los IDs inexistentes responden 404.

## Conversión de previews

Instala Python desde [python.org](https://www.python.org/downloads/), no la versión de Microsoft Store: Java debe poder iniciar el ejecutable como un proceso hijo. Instala `fonttools` y `brotli` usando ese mismo `python.exe`:

```powershell
& "C:\Users\TU_USUARIO\AppData\Local\Programs\Python\Python311\python.exe" -m pip install fonttools brotli
```

Copia `src/main/resources/application-local.properties.example` como `src/main/resources/application-local.properties` y ajusta la ruta de `font.converter.python` al `python.exe` instalado. El archivo local está ignorado por Git; el `.example` permanece versionado. `FONT_CONVERTER_PYTHON` y la propiedad Java `-Dfont.converter.python` también permiten seleccionar el ejecutable.

Arranca con el perfil local:

```powershell
.\mvnw.cmd -Dspring-boot.run.profiles=local spring-boot:run
```

Al iniciar, la aplicación comprueba `fontTools`. Si no está disponible, registra un aviso y continúa sin generar previews.

## Arrancar el backend en PowerShell

Requisitos: JDK 21 o compatible, PostgreSQL con el esquema ya creado y Python instalado desde [python.org](https://www.python.org/downloads/) para generar previews. No uses el alias de Microsoft Store como ruta de `FONT_CONVERTER_PYTHON`. Instala `fonttools` y `brotli` con el mismo intérprete que configurará la aplicación:

```powershell
$pythonPath = "C:/Users/TU_USUARIO/AppData/Local/Programs/Python/Python311/python.exe"
& $pythonPath -m pip install fonttools brotli
& $pythonPath --version
```

Desde la carpeta del proyecto, define las credenciales localmente en la sesión actual. `JWT_SECRET` debe tener al menos 32 bytes; no pegues secretos reales en el README ni en el chat:

```powershell
$env:DB_PASSWORD = Read-Host "Contraseña de PostgreSQL para juan_admin"
$env:JWT_SECRET = Read-Host "JWT_SECRET nuevo (mínimo 32 bytes)"
$env:SUPABASE_SECRET_KEY = Read-Host "Secret key de Supabase"
$env:FONT_CONVERTER_PYTHON = $pythonPath
```

`FONT_CONVERTER_PYTHON` es opcional. Si no la defines, el conversor usa `python` desde `PATH`. Una propiedad `-Dfont.converter.python` o un valor configurado en `application-local.properties` tiene prioridad sobre la variable de entorno. Para comprobar la configuración antes de iniciar:

```powershell
if ($env:FONT_CONVERTER_PYTHON) {
    & $env:FONT_CONVERTER_PYTHON -m fontTools.subset --help
} else {
    python -m fontTools.subset --help
}
```

Arranca el backend:

```powershell
.\mvnw spring-boot:run
```

Las variables `$env:...` solo duran mientras esa ventana de PowerShell siga abierta; vuelve a definirlas en una terminal nueva. La aplicación debe mostrar `Started BackendApplication` y Tomcat escuchando en el puerto 8080. Si Python/fontTools no se pueden ejecutar, se registra un `WARN` y el backend arranca sin previews.

Como alternativa, copia `src/main/resources/application-local.properties.example` a `src/main/resources/application-local.properties`, edita ahí la ruta de Python y arranca con el perfil local:

```powershell
Copy-Item src/main/resources/application-local.properties.example src/main/resources/application-local.properties
.\mvnw "-Dspring-boot.run.profiles=local" spring-boot:run
```

El archivo `application-local.properties` está excluido de Git; el `.example` se versiona.

## Persistencia

Hibernate está configurado para validar el esquema, no para crearlo ni actualizarlo. La base debe estar preparada antes de iniciar la aplicación. Hay un script de normalización PostgreSQL en `src/main/resources/db/normalizar_tipos_postgresql.sql`; revisa su contenido y respáldate antes de aplicarlo a una base con datos.

## Configuración relevante

- `src/main/resources/application.properties`: valores de configuración activa.
- `src/main/resources/application-example.properties`: referencia de configuración con contraseña por variable de entorno.
- `pom.xml`: versión de Java, Spring Boot y dependencias.
- `ANALISIS_ARQUITECTURA.md`: revisión de fortalezas, riesgos y recomendaciones.

En producción, configura credenciales y orígenes CORS mediante el entorno de despliegue y desactiva el registro detallado de SQL (`spring.jpa.show-sql`).

## Pruebas y empaquetado

```powershell
.\mvnw.cmd test
.\mvnw.cmd clean package
java -jar .\target\demo-0.0.1-SNAPSHOT.jar
```

Las pruebas no necesitan base de datos ni Supabase: usan Mockito, `@WebMvcTest` y `MockRestServiceServer`. La única prueba que llama a Supabase de verdad se omite si no hay clave.
