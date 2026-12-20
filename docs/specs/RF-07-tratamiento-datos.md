# RF-07 · Tratamiento de datos personales (habeas data)

**Estado:** en desarrollo · **Ramas:** `feature/backTratamientoDatos`, `feature/frontTratamientoDatos`

## Requisito

La aplicación recoge datos personales (nombre, apellidos, correo, teléfono, ubicación, foto). Conforme a la Ley 1581 de 2012 y el Decreto 1377 de 2013 (compilado en el Decreto 1074 de 2015), el sistema debe:

1. Pedir **autorización previa, expresa e informada** antes de recoger los datos, y **conservar prueba** de ella.
2. Publicar la **Política de tratamiento de datos personales** y pedir de nuevo la aceptación cuando cambie.
3. Permitir al titular **conocer, actualizar, rectificar y suprimir** sus datos y **revocar** la autorización.

> El texto de la política es una plantilla con los datos del responsable marcados como **[PENDIENTE]**. Debe completarlo y revisarlo un abogado antes de producción.

## Reglas

| ID | Regla |
|---|---|
| RN-1 | El registro público exige `aceptaTratamiento: true`; si falta, 400 "Debes aceptar la Política de tratamiento de datos personales." La casilla del formulario empieza **sin marcar**. |
| RN-2 | Cada aceptación o revocación se guarda como una fila **nueva** de `consentimiento` (nunca se modifica): usuario, tipo, versión de la política, aceptado o revocado, fecha, IP y navegador. Es la prueba de la autorización. |
| RN-3 | La versión vigente se configura en `app.privacidad.politica-version` (y su fecha en `app.privacidad.politica-vigente-desde`). Al cambiar el texto de la política se cambian la versión del backend y la que muestra la página del frontend. |
| RN-4 | Si el usuario no ha aceptado la versión vigente (cuentas anteriores a RF-07, creadas por un administrador o tras un cambio de política), al entrar a la app se muestra una ventana que **no se puede cerrar** con "Aceptar y continuar" o "Cerrar sesión". |
| RN-5 | La aceptación de una versión distinta de la vigente se rechaza (409) para que nadie acepte un texto que no vio. |
| RN-6 | Los correos de novedades y promociones son una autorización **aparte y opcional** (`MARKETING`); se activa o desactiva desde Configuración y no afecta el uso de la cuenta. Por ahora el registro no la ofrece. |
| RN-7 | **Conocer:** `GET /api/usuarios/me/datos` descarga en JSON el perfil y el historial de autorizaciones. **Actualizar y rectificar:** Configuración (RF-04). |
| RN-8 | **Suprimir y revocar:** `DELETE /api/usuarios/me` con la contraseña actual. Revocar la autorización obligatoria equivale a eliminar la cuenta, porque sin ella no se puede prestar el servicio. |
| RN-9 | Si el usuario no tiene compras ni descargas, la cuenta se **borra** (con sus sesiones, autorizaciones y foto). Si las tiene, se **anonimiza**: nombre "Usuario eliminado", username y correo irrecuperables, sin apellidos, teléfono, ubicación ni foto, contraseña aleatoria y estado INACTIVO; las compras se conservan por obligación tributaria y queda registrada la revocación. |
| RN-10 | Eliminar la cuenta cierra todas sus sesiones y la cierra en todas las pestañas; el login muestra "Tu cuenta fue eliminada." |
| RN-11 | La política es pública en `/legal/tratamiento-datos` y se enlaza desde el registro, el login y la ventana de aceptación. |

## Rutas

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| GET | `/api/privacidad/politica` | Público | `{version, vigenteDesde}` |
| POST | `/api/usuarios` | Público | Registro, ahora con `aceptaTratamiento` (`aceptaMarketing` opcional, el formulario no lo envía) |
| GET | `/api/usuarios/me/privacidad` | Autenticado | Versión vigente y aceptada, si debe aceptar, marketing e historial |
| POST | `/api/usuarios/me/consentimiento` | Autenticado | `{version}` acepta la política vigente |
| PUT | `/api/usuarios/me/marketing` | Autenticado | `{acepta}` |
| GET | `/api/usuarios/me/datos` | Autenticado | Descarga JSON de sus datos |
| DELETE | `/api/usuarios/me` | Autenticado | `{password}` elimina o anonimiza la cuenta (204) |

## Criterios de aceptación → pruebas

| Regla | Prueba |
|---|---|
| RN-1, RN-2 | `PrivacidadServiceTest.registroSinAceptarEsRechazado`, `registroGuardaPruebaDeLaAutorizacion` |
| RN-4, RN-5 | `PrivacidadServiceTest.requiereAceptarSiNoHayVersionVigente`, `aceptarOtraVersionEsRechazado` |
| RN-6 | `PrivacidadServiceTest.marketingSeActivaYDesactiva` |
| RN-8, RN-9 | `PrivacidadServiceTest.eliminarSinCompras…`, `eliminarConComprasAnonimiza`, `eliminarConPasswordIncorrecta…` |
| Frontend | `register-form` (casilla obligatoria), `privacy.service.spec.ts`, `consent-dialog`, `privacy-section.spec.ts` |
