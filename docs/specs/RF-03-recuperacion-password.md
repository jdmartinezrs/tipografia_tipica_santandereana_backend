# RF-03 · Recuperación de contraseña (backend)

| Campo | Valor |
|---|---|
| Identificador | RF-03 |
| Estado | **Backend implementado** (pendiente: prueba manual de punta a punta) |
| Rama | `feature/backRecuperacionPassword` |
| Contraparte frontend | `feature/frontRecuperacionPassword` (spec aparte) |

## 1. Objetivo

Permitir que un usuario que olvidó su contraseña solicite un enlace temporal a su correo registrado y, con ese enlace, establezca una contraseña nueva de forma segura.

## 2. Reglas de negocio

| # | Regla |
|---|---|
| RN-1 | El enlace expira a los **10 minutos** de haberse generado. El valor es configurable (`app.auth.reset-token-minutes`), pero la aplicación no arranca si se configura más de 10. |
| RN-2 | El enlace es de **un solo uso**: al usarse con éxito queda inválido. |
| RN-3 | Al pedir un enlace nuevo, los enlaces anteriores aún activos del mismo usuario quedan invalidados. Solo vale el último. |
| RN-4 | La respuesta a la solicitud es **siempre la misma**, exista o no el correo, para no revelar qué correos están registrados. |
| RN-5 | Los usuarios con estado `INACTIVO` no reciben correo (la respuesta sigue siendo la misma). |
| RN-6 | Límite: como máximo **3 solicitudes por usuario cada 15 minutos**. Las que pasen el límite responden igual, pero no envían correo. |
| RN-7 | La contraseña nueva sigue las mismas reglas que el cambio de contraseña actual: 8 a 72 caracteres, con al menos una letra y un número. |
| RN-8 | Al restablecer la contraseña se **cierran todas las sesiones** del usuario (se revocan sus refresh tokens) y se reinician `intentos_fallidos` y `bloqueado_hasta`. |
| RN-9 | El token nunca se guarda en claro: en la base de datos solo se guarda su hash SHA-256, igual que los refresh tokens. |
| RN-10 | Tras el cambio exitoso se envía un correo de aviso: «tu contraseña fue cambiada». |

## 3. Contrato de la API

Todos los endpoints son públicos: ya caen bajo `/api/auth/**` con `permitAll` en `SecurityConfig`.

### 3.1 Solicitar enlace

`POST /api/auth/password/olvido`

```json
{ "email": "ana@correo.com" }
```

| Caso | Respuesta |
|---|---|
| Cualquier correo con formato válido (exista o no) | `202 Accepted` + `{ "mensaje": "Si el correo está registrado, recibirás un enlace para restablecer tu contraseña." }` |
| Correo vacío o con formato inválido | `400 Bad Request` (validación estándar) |

El correo se envía de forma **asíncrona**, para que el tiempo de respuesta no revele si el usuario existe.

### 3.2 Validar enlace (antes de mostrar el formulario)

`POST /api/auth/password/validar`

```json
{ "token": "<token del enlace>" }
```

| Caso | Respuesta |
|---|---|
| Token vigente y sin usar | `204 No Content` |
| Token inexistente, expirado, usado o invalidado | `400 Bad Request` + `{ "status": 400, "mensaje": "El enlace no es válido o ha expirado. Solicita uno nuevo." }` |

### 3.3 Restablecer contraseña

`POST /api/auth/password/restablecer`

```json
{ "token": "<token del enlace>", "passwordNueva": "NuevaClave123" }
```

| Caso | Respuesta |
|---|---|
| Token válido + contraseña válida | `204 No Content` |
| Token inválido, expirado o usado | `400` con el mismo mensaje genérico de 3.2 |
| Contraseña que no cumple RN-7 | `400` (validación estándar) |

> Se usa `POST` con el token en el cuerpo, nunca en la URL de la API, para que no quede en los logs del servidor.

## 4. Enlace enviado por correo

```
{app.frontend.url}/auth/restablecer-password?token=<token>
```

- `app.frontend.url` sale de la configuración (por defecto `http://localhost:4200`).
- Token: 32 bytes aleatorios de `SecureRandom`, codificados en Base64 URL-safe y sin relleno.
- El frontend debe usar `Referrer-Policy: no-referrer` en esa página para que el token no se filtre a terceros.

## 5. Modelo de datos

Nueva tabla. Hay que crearla con un script SQL manual, porque `ddl-auto=validate` no la crea sola: `src/main/resources/db/password_reset_token_postgresql.sql`.

```sql
CREATE TABLE IF NOT EXISTS password_reset_token (
    password_reset_token_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id       BIGINT      NOT NULL REFERENCES usuario(usuario_id) ON DELETE CASCADE,
    token_hash       VARCHAR(64) NOT NULL UNIQUE,
    fecha_creacion   TIMESTAMPTZ NOT NULL DEFAULT now(),
    fecha_expiracion TIMESTAMPTZ NOT NULL,
    fecha_uso        TIMESTAMPTZ NULL,         -- se llena al usarlo
    invalidado       BOOLEAN     NOT NULL DEFAULT FALSE
);
CREATE INDEX IF NOT EXISTS ix_prt_usuario    ON password_reset_token(usuario_id, fecha_creacion);
CREATE INDEX IF NOT EXISTS ix_prt_expiracion ON password_reset_token(fecha_expiracion);
```

Un token es **válido** si: `fecha_uso IS NULL AND invalidado = FALSE AND fecha_expiracion > now()`.

Una tarea programada borra los tokens que llevan más de 24 h expirados, igual que hace `RefreshTokenCleanup`.

## 6. Diseño técnico

| Pieza | Ubicación |
|---|---|
| `PasswordResetController` | `auth/controller/` |
| `PasswordResetService` | `auth/service/`: genera, valida y consume tokens |
| `PasswordResetToken` + repositorio | `auth/model/`, `auth/repository/` |
| DTOs `OlvidoPasswordRequest`, `ValidarTokenRequest`, `RestablecerPasswordRequest` | `auth/dto/` |
| `EmailService` (interfaz) + `SmtpEmailService` | `notificacion/`: envío asíncrono con `@Async` |
| Limpieza programada | se amplía la tarea de limpieza existente o se crea `PasswordResetTokenCleanup` |

**Dependencia nueva:** `spring-boot-starter-mail`.

**Configuración nueva** (todo por variables de entorno, sin secretos en el repositorio):

```properties
app.auth.reset-token-minutes=${AUTH_RESET_TOKEN_MINUTES:10}
app.auth.reset-max-requests=${AUTH_RESET_MAX_REQUESTS:3}
app.auth.reset-window-minutes=${AUTH_RESET_WINDOW_MINUTES:15}
app.frontend.url=${FRONTEND_URL:http://localhost:4200}
app.mail.from=${MAIL_FROM:no-reply@tipografiatipica.com}
spring.mail.host=${MAIL_HOST:localhost}
spring.mail.port=${MAIL_PORT:1025}
spring.mail.username=${MAIL_USERNAME:}
spring.mail.password=${MAIL_PASSWORD:}
spring.mail.properties.mail.smtp.auth=${MAIL_SMTP_AUTH:false}
spring.mail.properties.mail.smtp.starttls.enable=${MAIL_SMTP_STARTTLS:false}
```

> Las respuestas usan la clave `mensaje`, igual que el resto de errores de `GlobalExceptionHandler`.

En desarrollo hay dos modos, que solo cambian por variables de entorno:

| Modo | Para qué | Configuración |
|---|---|---|
| **Mailpit** (valor por defecto) | Pruebas rápidas; los correos no salen de la máquina | `localhost:1025`, sin usuario |
| **Gmail SMTP** | Recibir correos reales en local mientras no haya dominio | `MAIL_HOST=smtp.gmail.com`, `MAIL_PORT=587`, `MAIL_USERNAME=<tu gmail>`, `MAIL_PASSWORD=<contraseña de aplicación>`, `MAIL_FROM=<tu gmail>`, `MAIL_SMTP_AUTH=true`, `MAIL_SMTP_STARTTLS=true` |

Gmail exige tener activa la verificación en dos pasos y usar una contraseña de aplicación (nunca la contraseña normal), y permite unos 500 correos al día. Las credenciales nunca se suben al repositorio.

### Flujo de restablecer (una sola transacción)

1. Calcular el hash del token y buscarlo con bloqueo pesimista (`PESSIMISTIC_WRITE`) para evitar dos usos simultáneos.
2. Si no es válido, responder `400` con el mensaje genérico.
3. Guardar `passwordHash = encoder.encode(passwordNueva)`, `intentosFallidos = 0` y `bloqueadoHasta = null`.
4. Marcar el token con `fecha_uso = now()` e invalidar los demás tokens activos del usuario.
5. Revocar todos los refresh tokens del usuario (`revokeAllByUsuarioId`).
6. Tras el commit, enviar el correo de aviso (RN-10).

## 7. Criterios de aceptación (→ pruebas)

| CA | Dado / Cuando / Entonces | Prueba |
|---|---|---|
| CA-1 | Dado un usuario activo, cuando pide recuperación con su correo (sin importar mayúsculas), entonces se crea un token y se envía un correo con el enlace. | `solicitudConCorreoRegistradoEnviaEnlace` |
| CA-2 | Dado un correo no registrado, cuando pide recuperación, entonces responde 202 con el mismo mensaje y no envía correo. | `solicitudConCorreoInexistenteRespondeIgualSinEnviar` |
| CA-3 | Dado un usuario inactivo, cuando pide recuperación, entonces responde 202 y no envía correo. | `usuarioInactivoNoRecibeCorreo` |
| CA-4 | Dado un usuario con 3 solicitudes en 15 min, cuando hace la 4.ª, entonces responde 202 y no se crea token ni se envía correo. | `superarLimiteNoEnviaCorreo` |
| CA-5 | Dado un token generado, cuando se usa después de 10 min, entonces responde 400 y la contraseña no cambia. | `tokenExpiradoEsRechazado` |
| CA-6 | Dado un token ya usado, cuando se reutiliza, entonces responde 400. | `tokenUsadoEsRechazado` |
| CA-7 | Dado que se pidieron 2 enlaces, cuando se usa el primero, entonces responde 400 (solo vale el último). | `nuevaSolicitudInvalidaTokensAnteriores` |
| CA-8 | Dado un token válido, cuando se envía una contraseña válida, entonces se actualiza el hash, el token queda usado, se revocan las sesiones y se reinicia el bloqueo. | `restablecerConTokenValidoActualizaPassword` |
| CA-9 | Dado un token válido, cuando la contraseña no cumple RN-7, entonces responde 400 y el token sigue sirviendo. | `passwordDebilEsRechazadaSinConsumirToken` (en `PasswordResetControllerTest`) |
| CA-10 | El token nunca se guarda en claro en la base de datos. | `seGuardaSoloElHashDelToken` |
| CA-11 | Los tres endpoints son accesibles sin JWT. | `olvidoEsPublico…`, `validarEsPublico…`, `restablecerEsPublico…` (en `PasswordResetControllerTest`) |

## 8. Fuera de alcance

- Pantallas del frontend (van en su propia spec).
- CAPTCHA y límite de peticiones por IP.
- Plantillas de correo con diseño elaborado: la primera versión usa HTML simple.

## 9. Preguntas abiertas

1. ~~Proveedor de correo en producción~~ **Decidido:** **Resend por SMTP** (`smtp.resend.com:587`, usuario `resend`, contraseña = API key). El envío sigue siendo SMTP genérico (`spring-boot-starter-mail`), sin SDK, así que cambiar de proveedor es solo configuración. **Requisito antes de desplegar:** comprar el dominio y verificarlo en Resend (registros DNS SPF/DKIM). Mientras no haya dominio, en desarrollo se usa Mailpit.
2. **URL del frontend en producción**, para `FRONTEND_URL`.
3. ¿Confirmas el correo de aviso tras el cambio (RN-10)?
4. ¿Te sirve el límite de 3 solicitudes cada 15 min (RN-6)?

## 10. Plan de tareas

1. [x] Script SQL + entidad `PasswordResetToken` + repositorio.
2. [x] `EmailService` + `SmtpEmailService` + dependencia mail + `@EnableAsync` + configuración.
3. [x] `PasswordResetService` (solicitar, validar, restablecer) con pruebas unitarias CA-1…CA-10.
4. [x] `PasswordResetController` + DTOs + prueba de seguridad CA-11.
5. [x] Limpieza programada de tokens.
6. [x] Actualizar `application-example.properties` (README pendiente) con las variables nuevas.
7. [ ] Prueba manual de punta a punta con Mailpit.
