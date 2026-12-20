# RF-02 · Autenticación y control de bloqueos por intentos fallidos

**Estado:** endurecimiento · **Ramas:** `feature/backSeguridadLogin`, `feature/frontSeguridadLogin`

## Requisito

Iniciar y cerrar sesión de forma segura (administradores y clientes), bloqueando temporalmente la cuenta tras 5 intentos fallidos consecutivos, con tokens de corta duración.

Criterios: (1) credenciales correctas → panel o tienda; (2) al llegar a 5 fallos seguidos con la misma cuenta, bloqueo temporal; (3) cerrar sesión invalida el token activo.

## Revisión del estado anterior

| Punto | Antes | Problema |
|---|---|---|
| Cierre de sesión | Revocaba solo el *refresh token* | El token de acceso seguía sirviendo hasta 15 min (CA-3 parcial) |
| Fin del bloqueo | El contador seguía en 5 | Un solo error volvía a bloquear |
| Mensajes | "Usuario y contraseña incorrectos" vs "Contraseña incorrecta"; "cuenta inactiva" sin validar contraseña | Permitían averiguar qué usuarios existen |
| Concurrencia | Contador leído y guardado sin bloqueo de fila | Intentos en paralelo se contaban de menos |
| Fuerza bruta distribuida | Solo límite por cuenta | Probar muchas cuentas desde una misma conexión no tenía freno |
| Frontend | Nunca renovaba el token | A los 15 min fallaban las peticiones |

## Reglas

| ID | Regla |
|---|---|
| RN-1 | Token de acceso JWT de 15 min (configurable) con `iss=tipografia-api` y `sid` (id de sesión). El backend valida firma, vigencia, emisor y que la sesión siga activa en **cada** petición. |
| RN-2 | Cada inicio de sesión crea una sesión (`refresh_token.sesion_id`). La renovación conserva el `sid` y rota el *refresh token*. |
| RN-3 | **Cerrar sesión** revoca todos los *refresh tokens* de esa sesión: el token de acceso deja de valer de inmediato (401). Tokens sin `sid` (emitidos antes del cambio) se rechazan. |
| RN-4 | Reutilizar un *refresh token* revocado cierra todas las sesiones del usuario (ya existía). Restablecer o cambiar la contraseña y el bloqueo manual por un administrador también cierran todas sus sesiones. |
| RN-5 | El 5.º fallo consecutivo bloquea la cuenta `app.auth.lock-minutes` (1 min por defecto). Durante el bloqueo se responde 403 sin comprobar la contraseña ni contar intentos. |
| RN-6 | Al **vencer** el bloqueo, el contador vuelve a 0: se dispone de otros 5 intentos. Un acceso correcto también lo reinicia. |
| RN-7 | Credenciales inválidas → siempre 401 "Usuario o contraseña incorrectos.", exista o no el usuario, y con el mismo costo de cálculo (se compara contra un hash ficticio). |
| RN-8 | Los usuarios inexistentes también "se bloquean" tras 5 fallos (en memoria), con la misma respuesta 403: el bloqueo no revela si la cuenta existe. |
| RN-9 | La cuenta inactiva solo se informa (403) si la contraseña es correcta; si no, cuenta como fallo genérico. |
| RN-10 | El contador se actualiza con bloqueo de fila (`SELECT … FOR UPDATE`): los intentos simultáneos se cuentan todos. |
| RN-11 | **Límite por conexión:** más de 20 fallos en 15 min desde la misma IP → 429 "Demasiados intentos desde esta conexión. Intenta más tarde." (configurable; en memoria). |
| RN-12 | El mensaje de bloqueo indica los minutos restantes reales; un bloqueo manual largo indica contactar al administrador. |
| RN-13 | El frontend renueva el token de acceso automáticamente ante un 401 (una sola renovación compartida por peticiones simultáneas) y reintenta la petición. Si la renovación falla, cierra la sesión local y lleva al login. |

## Criterios de aceptación → pruebas

| CA | Prueba |
|---|---|
| CA-1 credenciales correctas | `AuthServiceTest.loginCorrectoEmiteTokensConSesion` |
| CA-2 bloqueo al 5.º fallo | `AuthServiceTest.bloqueaAlLlegarAlMaximo`, `bloqueoNoCompruebaLaContrasenaNiSumaIntentos` |
| RN-6 | `AuthServiceTest.alVencerElBloqueoHayOtrosIntentos` |
| RN-7/8/9 | `usuarioInexistenteRecibeElMismoMensaje`, `usuarioInexistenteTambienSeBloquea`, `cuentaInactivaConClaveIncorrectaEsGenerica` |
| RN-11 | `LoginRateLimiterTest`, `AuthServiceTest.demasiadosFallosDesdeLaMismaIpDevuelve429` |
| CA-3 | `AuthServiceTest.logoutRevocaLaSesion`, `SesionActivaValidatorTest.elDecodificadorRechazaElTokenTrasCerrarSesion` |
| RN-13 | `auth.interceptor.spec.ts` |

## Despliegue

1. Ejecutar `src/main/resources/db/sesion_token_postgresql.sql` antes de arrancar el backend.
2. Las sesiones abiertas antes del cambio dejan de valer (sus tokens no tienen `sid`): cada usuario inicia sesión una vez más.
3. Detrás de un proxy o balanceador, configurar `server.forward-headers-strategy=native` para que el límite por IP use la IP real del cliente.
