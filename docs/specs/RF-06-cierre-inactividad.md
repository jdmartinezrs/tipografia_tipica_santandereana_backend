# RF-06 · Cierre de sesión por inactividad

**Estado:** en desarrollo · **Ramas:** `feature/backInactividad`, `feature/frontInactividad`

## Requisito

Cerrar automáticamente la sesión de cualquier usuario tras **15 minutos** de inactividad continuada. Después, cualquier solicitud protegida exige autenticarse de nuevo.

Criterios: (1) tras 15 minutos sin interacción, la sesión expira; (2) al intentar una acción protegida, el sistema lleva al inicio de sesión.

## Cómo encaja con RF-02

| Pieza | Responde | Duración |
|---|---|---|
| Token de acceso | ¿Inició sesión hace poco? | 15 min |
| Token de renovación | ¿Le doy otro token de acceso sin pedir la contraseña? | **12 h máximo absoluto** (antes 7 días) |
| Última actividad (nuevo) | ¿Estuvo activo en los últimos 15 min? | 15 min sin actividad |

La renovación sigue haciendo falta para el usuario activo; la regla nueva es que **solo se renueva, y el token de acceso solo vale, si hubo actividad en los últimos 15 minutos**.

## Reglas

| ID | Regla |
|---|---|
| RN-1 | Cada sesión guarda `refresh_token.ultima_actividad` (script `inactividad_postgresql.sql`). Si es null se usa `fecha_creacion`. |
| RN-2 | Cada petición autenticada registra actividad, como máximo una escritura por minuto y sesión. |
| RN-3 | Si pasaron más de `app.auth.idle-minutes` (15) **más 30 s de margen** sin actividad, el token de acceso se rechaza (401) aunque no haya vencido. |
| RN-4 | La renovación con una sesión inactiva revoca la sesión y responde 401 "Tu sesión se cerró por inactividad. Inicia sesión de nuevo." |
| RN-5 | El token de renovación dura `app.jwt.refresh-token-hours` (12 h): pasado ese tiempo hay que iniciar sesión aunque se haya estado activo. |
| RN-6 | `POST /api/auth/actividad` (autenticado, 204) registra actividad sin rotar tokens: el frontend lo usa cuando el usuario interactúa sin hacer peticiones (leer, hacer scroll). |
| RN-7 | **Frontend:** mouse, teclado, toques, rueda y scroll cuentan como actividad. La hora se comparte entre pestañas (`localStorage`). |
| RN-8 | A los 14 min sin actividad aparece "¿Sigues ahí?" con cuenta regresiva de 60 s y los botones "Seguir conectado" y "Cerrar sesión". Mientras está abierto, solo esos botones cuentan como actividad. |
| RN-9 | A los 15 min se cierra la sesión (también en el backend) y se lleva al login con el aviso "Tu sesión se cerró por inactividad." El cierre y el aviso se sincronizan en todas las pestañas. |
| RN-10 | Al volver a una pestaña dormida, o al abrir la app con una sesión guardada, se mide el tiempo real transcurrido: si superó el límite, se cierra la sesión sin esperar. |
| RN-11 | Si una acción protegida recibe 401 y la renovación falla, se lleva al login (CA-2), con el motivo "inactividad" o "sesión expirada". |
| RN-12 | La renovación del token se coordina entre pestañas (Web Locks): si otra pestaña ya renovó, se usa ese token y no se reutiliza el anterior (evita que la detección de reutilización cierre todas las sesiones). |
| RN-13 | "Recordarme" pasa a **"Recordar mi usuario"**: solo rellena el username la próxima vez; nunca guarda la contraseña ni alarga la sesión. |
| RN-14 | Los tokens se guardan en `localStorage` para que las pestañas compartan la sesión. Cerrar el navegador no la alarga: al volver se aplica RN-10. |
| RN-15 | El login y la renovación devuelven `inactividadMinutos`; el frontend usa ese valor (no uno propio) para el aviso y el cierre. Si el límite es menor de 2 min, el aviso dura la mitad del límite. |

## Criterios de aceptación → pruebas

| CA | Prueba |
|---|---|
| CA-1 (backend) | `SesionActivaValidatorTest.rechazaSesionInactiva`, `AuthServiceTest.refreshConSesionInactivaSeRechaza` |
| RN-2 | `SesionActivaValidatorTest.registraActividadComoMaximoUnaVezPorMinuto` |
| RN-5 | `AuthServiceTest.loginCorrectoEmiteTokensConSesion` (12 h) |
| CA-1 (frontend) | `idle.service.spec.ts`: aviso a los 14 min, cierre a los 15, la actividad reinicia, sincroniza pestañas |
| CA-2 | `auth.interceptor.spec.ts`: renovación rechazada → login con motivo |
| RN-10 | `auth.guard.spec.ts`, `idle.service.spec.ts` (pestaña dormida) |
| RN-12 | `auth.interceptor.spec.ts` (otra pestaña ya renovó) |
| RN-13 | `login-form.spec.ts` |

## Pruebas manuales

Para no esperar 15 minutos: `app.auth.idle-minutes=2` en `application-local.properties` del backend (aviso al minuto, cierre a los 2). El frontend toma ese valor al iniciar sesión.
