# RF-04 · Edición de perfil de cliente

| Campo | Valor |
|---|---|
| Identificador | RF-04 |
| Estado | **Implementado** en ambas ramas (pendiente: prueba manual con la API real) |
| Ramas | backend `feature/backEdicionPerfil` · frontend `feature/frontEdicionPerfil` (ambas desde `develop`) |

## 1. Requisito

**Descripción:** el cliente puede consultar y editar su información de perfil: nombre, correo electrónico, tipo de cliente y ciudad.

**Regla de funcionamiento:** si el cliente cambia su correo, el sistema debe validar obligatoriamente que no esté registrado por otro usuario.

**Criterios de aceptación:**
1. El cliente visualiza sus datos actuales de perfil.
2. Puede modificar nombre, tipo de cliente, ciudad y correo.
3. Si el nuevo correo ya está en uso, el sistema rechaza el cambio y muestra un mensaje de error.

## 2. Punto de partida

| Pieza | Estado actual |
|---|---|
| `GET /api/usuarios/me` | ✅ Existe: devuelve el perfil del usuario autenticado. |
| `PUT /api/usuarios/me` con `UsuarioMeUpdateRequest` (nombre, apellidos, email, tipoCliente, ciudadId, telefono) | ✅ Existe. |
| Validación de correo único | ✅ Existe: `validarUnicos` compara sin distinguir mayúsculas, excluye al propio usuario y responde `409` "El email ya está registrado". **Cumple la regla, pero no tiene pruebas.** |
| Tablas `pais` → `departamento` → `ciudad` y `usuario.ciudad_id` | Existen, pero sin datos versionados ni endpoints. |
| Frontend: pantalla de perfil | ❌ No existe. |
| Frontend: ubicación | Lista escrita a mano en `LocationsService` (3 países). |

**Conclusión:** el backend del perfil está casi listo. El trabajo real es **(a)** la fuente de ubicación con una API, **(b)** pulir validaciones y pruebas y **(c)** la pantalla de perfil.

## 3. Ubicación con una API externa: opciones evaluadas

| API | Qué ofrece | Plan gratuito | Pros | Contras |
|---|---|---|---|---|
| **CountryStateCity (countrystatecity.in)** | Países → estados/departamentos → ciudades; ISO2, indicativo telefónico, banderas | Gratis con clave; el límite figura como ~3.000 solicitudes al mes (fuentes no coinciden: confirmar al crear la cuenta) | Hecha exactamente para listas en cascada; respuestas limpias; incluye indicativo; datos abiertos (base dr5hn, licencia ODbL) | Límite bajo: **obliga a cachear**; el plan gratuito pide atribución; la clave no puede ir en el frontend |
| GeoNames | Jerarquía mundial (`/children`), nombres en español (`lang=es`) | ~10.000 créditos/día y 1.000/hora por usuario | Muy completa y antigua; buen límite | Mezcla veredas, corregimientos y caseríos con municipios: listas "ruidosas"; ids numéricos poco legibles; HTTP básico |
| DIVIPOLA en datos.gov.co (Socrata) | Departamentos y municipios oficiales de Colombia (DANE) | Gratis (con token de aplicación para no ser limitado) | Fuente oficial, códigos DANE | **Solo Colombia** |
| Google Places Autocomplete | Autocompletado de lugares | De pago por uso | Excelente para direcciones | No da listas jerárquicas; costo; no encaja con desplegables |

### Recomendación: **CountryStateCity, consumida desde el backend con caché**

```
Angular ──► /api/ubicaciones/... (backend) ──► caché 24 h ──► api.countrystatecity.in
                                              (la clave CSC_API_KEY solo vive en el backend)
```

- **El frontend nunca llama a la API directamente.** La clave queda oculta, como recomienda el proveedor.
- **La caché en el backend** (Caffeine, 24 h) hace que países, departamentos y ciudades se pidan a la API una vez al día como mucho. Unos cientos de llamadas al mes caben de sobra en el plan gratuito.
- **Si la API falla,** las listas que ya están en caché siguen funcionando. Si no hay caché, el perfil muestra los demás datos y un error solo en ubicación, con opción de reintentar.
- **Cambiar de proveedor** (por ejemplo a GeoNames o a datos propios) solo toca el adaptador `UbicacionProvider` (§6), no el resto del sistema.

### ¿Cómo se guarda la ciudad del usuario? (híbrido)

`usuario.ciudad_id` es una clave foránea a la tabla local `ciudad`, así que hay dos caminos:

| Opción | Comentario | Veredicto |
|---|---|---|
| **Híbrido:** la API da las listas; al guardar, el backend registra en las tablas locales el país, el departamento y la ciudad elegidos (si aún no están) con el código de la API, y asigna `ciudad_id` | Se mantiene la clave foránea y el modelo actual; el perfil se lee sin llamar a la API; las tablas se llenan solas con las ciudades que realmente usan los clientes | ✅ **Recomendada** |
| Guardar solo el código externo en `usuario` | Pierde la clave foránea y obliga a llamar a la API para mostrar el perfil | ❌ |

## 4. Reglas de negocio

| # | Regla |
|---|---|
| RN-1 | El cliente solo ve y edita **su propio** perfil (`/me`, identificado por el JWT). |
| RN-2 | El correo nuevo se normaliza (sin espacios) y se valida sin distinguir mayúsculas contra **todos los demás** usuarios. Si existe → `409` "El correo ya está registrado por otro usuario". Conservar su propio correo nunca es un error. |
| RN-3 | El nombre es obligatorio (máx. 100). Si `tipoCliente = PERSONA`, los apellidos son obligatorios (regla que ya existe). |
| RN-4 | El tipo de cliente (`PERSONA`, `EMPRESA` o `AGENCIA`) se puede cambiar; si no se envía, se conserva. |
| RN-5 | La ubicación se envía como **país (ISO2) + departamento (ISO) + ciudad (id de la API)**. El backend comprueba contra la API (con caché) que la ciudad pertenece a ese departamento y ese país; si no → `400` "La ubicación seleccionada no es válida". |
| RN-6 | Al cambiar el país se vacían departamento y ciudad; al cambiar el departamento se vacía la ciudad. Los desplegables dependientes están deshabilitados hasta elegir su nivel superior. |
| RN-9 | **Cambiar el correo exige la contraseña actual** (`passwordActual`); sin ella → `400`, incorrecta → `400`. Tras el cambio se envía un aviso al **correo anterior** con el nuevo enmascarado (`j***@gmail.com`). Conservar el mismo correo (sin importar mayúsculas) no pide contraseña. |
| RN-10 | **Edición parcial:** el cliente cambia uno, varios o todos los campos. Todo campo ausente o `null` se conserva; en apellidos y teléfono, el texto vacío borra el valor. El frontend envía solo lo modificado (`PATCH /api/usuarios/me`; `PUT` se mantiene por compatibilidad con la misma semántica). Si se elige país, departamento y ciudad son obligatorios. |
| RN-11 | La regla de apellidos para `PERSONA` solo se revisa si la solicitud cambia el tipo o los apellidos: datos antiguos incompletos no bloquean otros cambios. Nombre y correo no pueden quedar vacíos. |
| RN-7 | El `username` no se edita aquí: es el identificador de sesión (`sub` del JWT). |
| RN-8 | Los campos de seguridad no se pueden cambiar desde el perfil: rol, estado y bloqueo. |

## 5. Contrato de la API

### 5.1 Ubicaciones (nuevas, **públicas** para que el registro también pueda usarlas)

| Método y ruta | Respuesta 200 |
|---|---|
| `GET /api/ubicaciones/paises` | `[{ "iso2": "CO", "nombre": "Colombia", "indicativo": "+57" }]` |
| `GET /api/ubicaciones/paises/{iso2}/departamentos` | `[{ "iso": "SAN", "nombre": "Santander" }]` |
| `GET /api/ubicaciones/paises/{iso2}/departamentos/{iso}/ciudades` | `[{ "id": 20768, "nombre": "Bucaramanga" }]` |

- Listas ordenadas alfabéticamente.
- `Cache-Control: public, max-age=86400`.
- Si la API externa no está disponible y no hay caché → `503` "La información de ubicación no está disponible en este momento".

### 5.2 Perfil

**`GET /api/usuarios/me`** (ya existe; se amplía la parte de ciudad):

```json
{ "usuarioId": 5, "nombre": "Juan", "apellidos": "Martínez", "username": "juan", "email": "juan@correo.com",
  "tipoCliente": "PERSONA", "telefono": "+573001234567",
  "ciudad": { "ciudadId": 12, "nombre": "Bucaramanga" },
  "ubicacion": { "pais": { "iso2": "CO", "nombre": "Colombia", "indicativo": "+57" },
                 "departamento": { "iso": "SAN", "nombre": "Santander" },
                 "ciudad": { "id": 20768, "nombre": "Bucaramanga" } } }
```

**`PUT /api/usuarios/me`** (ya existe; cambia la forma de enviar la ciudad):

```json
{ "nombre": "Juan", "apellidos": "Martínez", "email": "nuevo@correo.com", "tipoCliente": "PERSONA",
  "telefono": "+573001234567", "ubicacion": { "paisIso2": "CO", "departamentoIso": "SAN", "ciudadId": 20768 },
  "passwordActual": "solo si cambia el correo" }
```

| Caso | Respuesta |
|---|---|
| Datos válidos | `200` con el perfil actualizado |
| Correo usado por otro usuario | `409` + `mensaje` |
| Validación (nombre vacío, correo inválido, apellidos faltantes para PERSONA, tipo vacío) | `400` + `mensaje` |
| Ubicación inconsistente o inexistente | `400` + `mensaje` |
| API de ubicación caída sin caché | `503` + `mensaje` (no se guarda nada) |
| Sin sesión | `401` |

> `ciudadId` (id local) se mantiene en el endpoint de administrador `PUT /api/usuarios/{id}` para no romperlo.

## 6. Diseño técnico

**Backend**
- `ubicacion/UbicacionProvider` (interfaz) + `CountryStateCityProvider` (`RestClient`, cabecera `X-CSCAPI-KEY`, tiempos de espera de 5 s).
- `ubicacion/UbicacionService`:
  - Listas con `@Cacheable` (Caffeine, TTL 24 h).
  - `resolver(paisIso2, departamentoIso, ciudadId)`: valida RN-5 y hace el *upsert* en `pais`/`departamento`/`ciudad` por código externo, devolviendo la `Ciudad` local.
- `ubicacion/UbicacionController`: endpoints de §5.1; `SecurityConfig` añade `GET /api/ubicaciones/**` a `permitAll`.
- `UsuarioService.actualizarMe`: usa `UbicacionService.resolver`, aplica RN-2 a RN-4 y unifica el mensaje de correo duplicado.
- Dependencias: `spring-boot-starter-cache` + `caffeine`.
- Configuración: `app.ubicacion.csc.api-key=${CSC_API_KEY:}` y `app.ubicacion.csc.base-url=https://api.countrystatecity.in/v1`. La clave va solo en `application-local.properties` o en variables de entorno.

**Base de datos** (`db/ubicacion_externa_postgresql.sql`, manual):
- `pais.indicativo_tel VARCHAR(10)`.
- `departamento.codigo_iso VARCHAR(10)` + único `(pais_id, codigo_iso)` (la tabla ya tenía una columna `codigo` BIGINT, que no se toca).
- `ciudad.codigo_externo BIGINT UNIQUE`.

**Frontend**
- `LocationsService` pasa a HTTP contra `/api/ubicaciones/...` y guarda en memoria lo ya consultado.
- Nueva ruta **`/settings`** (solo cliente, dentro del layout principal) con `SettingsPage`, abierta desde el botón **Settings** al pie de la barra lateral (solo para clientes):
  - **Modo vista:** nombre, apellidos, correo, tipo de cliente, teléfono y ubicación.
  - **Modo edición:** formulario con los mismos campos, `username` de solo lectura y desplegables en cascada de país, departamento y ciudad.
  - Botones **Guardar** y **Cancelar**; mensaje de éxito; el error `409` se muestra bajo el campo de correo.
- Si el correo cambia, aparece el campo "Contraseña actual" con el aviso de seguridad.
- El formulario de registro sigue usando la lista fija de `LocationsService` (pendiente de migrar a estos endpoints).

## 7. Criterios de aceptación → pruebas

| CA | Criterio | Pruebas |
|---|---|---|
| CA-1 | El cliente ve sus datos actuales, incluida la ubicación. | Backend `UsuarioServiceTest.obtenerPerfilIncluyeUbicacion` · Frontend `profile-page.spec`: muestra los datos de `GET /me` |
| CA-2 | Puede modificar nombre, tipo de cliente, ciudad y correo. | `UsuarioServiceTest.actualizarMeCambiaCampos` · `profile-page.spec`: envía el formulario y muestra éxito |
| CA-3 | Un correo usado por otro usuario se rechaza con mensaje. | `UsuarioServiceTest.correoDeOtroUsuarioDevuelve409` y `conservarPropioCorreoNoEsError` · `UsuarioControllerTest` (409 + mensaje) · `profile-page.spec`: muestra el error bajo el correo |
| CA-4 | La ubicación debe ser coherente (RN-5). | `UbicacionServiceTest.ciudadDeOtroDepartamentoEsRechazada`, `resolverCreaRegistrosLocalesUnaSolaVez` |
| CA-5 | Cambiar el país limpia los niveles dependientes (RN-6). | `profile-page.spec` |
| CA-6 | La API externa se cachea y su clave no llega al frontend. | `CountryStateCityProviderTest` (cabecera de la clave, servidor simulado) · `UbicacionServiceTest.segundaConsultaUsaCache` |
| CA-7 | Solo el propio usuario y sin cambiar campos de seguridad (RN-1, RN-8). | `UsuarioControllerTest`: `/me` sin token → 401 |

## 8. Fuera de alcance

- Cambio de contraseña desde el perfil (el endpoint `PUT /me/password` ya existe; la pantalla puede venir después).
- Cambio de `username`.
- Verificación del correo nuevo por enlace (ver la pregunta 2).

## 9. Preguntas abiertas

> **Resueltas:** clave creada (pregunta 1); se pide la contraseña al cambiar el correo y se avisa al anterior (pregunta 2); este documento es el RF-04 y se descartó el borrador de "registro con geolocalización" (pregunta 4). Pendiente: pregunta 3.

1. **Cuenta en CountryStateCity:** crea la cuenta en app.countrystatecity.in y genera la clave; irá en `application-local.properties` como `CSC_API_KEY`, igual que la de Gmail. Confirma ahí el límite real del plan gratuito.
2. **Seguridad al cambiar el correo:** como la recuperación de contraseña (RF-03) llega al correo, alguien con la sesión abierta podría cambiarlo y quedarse con la cuenta. **Recomiendo pedir la contraseña actual solo cuando cambia el correo**, y avisar al correo anterior. ¿Lo incluimos?
3. **¿El registro (RF-04 de geolocalización) debe usar estas mismas listas?** Los endpoints públicos lo permiten sin trabajo extra.
4. Hay dos documentos llamados RF-04 (*registro con geolocalización* y *edición de perfil*). ¿Cuál es la numeración correcta?

## 10. Plan de tareas

1. [x] Resolver las preguntas 1 a 4.
2. [x] Script SQL de columnas externas.
3. [x] Backend: pruebas → `UbicacionProvider` + caché → `UbicacionController` → `UsuarioService.actualizarMe`.
4. [x] Frontend: pruebas → `LocationsService` HTTP → `ProfilePage` y ruta `/perfil` → enlace "Mi perfil".
5. [ ] Prueba manual con la API real.

## Ampliación: ubicación en el registro

| ID | Regla |
|---|---|
| RN-12 | El registro público (`POST /api/usuarios` sin sesión de administrador) exige `ubicacion` (`paisIso2`, `departamentoIso`, `ciudadId`); sin ella responde 400 "Selecciona tu país, departamento y ciudad." Se resuelve y guarda igual que en la edición de perfil (RN-7). Los administradores pueden seguir creando usuarios sin ubicación. |
| RN-13 | El formulario de registro usa la misma cascada país → departamento → ciudad que Settings, con Colombia preseleccionada. Al elegir país se sugiere su indicativo telefónico si el teléfono aún está vacío. Si la API de ubicación falla, se muestra el error con la opción de reintentar. |

Pruebas: `UsuarioServiceTest` (registroPublicoSinUbicacionEsRechazado, registroPublicoGuardaLaCiudadResuelta, administradorPuedeCrearSinUbicacion) y `register-form.spec.ts`.
