# RF-05 · Foto de perfil del cliente

**Estado:** en desarrollo · **Ramas:** `feature/backFotoPerfil`, `feature/frontFotoPerfil` (salen de las ramas de RF-04)

## Requisito

El cliente puede subir, cambiar y quitar una foto de perfil desde **Configuración**. La foto aparece como avatar en el encabezado, en lugar del buscador (que no tenía funcionalidad). Sin foto, el avatar muestra las iniciales.

## Decisiones

| Tema | Decisión | Motivo |
|---|---|---|
| Almacenamiento | Bucket de Supabase **`avatares-usuarios`**, público, límite 2 MB, MIME `image/jpeg` e `image/png`, sin versionado | Reglas distintas a las fuentes; URL estable y cacheable para el avatar |
| Escritura | Solo el backend sube y borra, con la clave secreta. El bucket no tiene políticas de escritura | Nadie más puede subir archivos |
| Nombre del archivo | `usuarios/{usuarioId}/{uuid}.{jpg|png}`, nuevo en cada subida | No se puede adivinar; el navegador no muestra la foto vieja en caché |
| Base de datos | Columna `usuario.foto_key VARCHAR(255)` (script `db/foto_perfil_postgresql.sql`) | Se guarda la ruta, no la URL: cambiar de bucket o dominio no toca los datos |
| Procesamiento | El frontend recorta al centro, reduce a 512 px y convierte a JPEG (o PNG si tiene transparencia). El backend vuelve a decodificar, recorta y guarda a 256×256 | Cualquier formato que el navegador abra sirve (incluido WebP); el re-guardado borra metadatos EXIF (p. ej. GPS) |

## Reglas de negocio

| ID | Regla |
|---|---|
| RN-1 | Solo el propio usuario autenticado cambia su foto (`/api/usuarios/me/foto`). |
| RN-2 | Se aceptan JPEG y PNG verificados por su contenido (bytes iniciales), no por la extensión ni por el `Content-Type`. Otro contenido → 400 "La imagen debe ser JPEG o PNG." |
| RN-3 | Máximo 2 MB → 400 "La imagen no puede superar 2 MB." Archivo vacío → 400 "Selecciona una imagen." Por encima del límite de multipart del servidor → 413 con el mismo mensaje. |
| RN-4 | Imágenes de más de 6000 px por lado se rechazan antes de decodificarlas (400 "La imagen es demasiado grande.") para evitar consumo excesivo de memoria. |
| RN-5 | La imagen se re-codifica a 256×256 recortada al centro: PNG si tiene transparencia, JPEG (calidad 0,85) si no. |
| RN-6 | Al cambiar la foto, la anterior se borra del bucket **después** de confirmar la transacción. Si la transacción falla, se borra la nueva. Un error al borrar no falla la petición (se registra en el log). |
| RN-7 | Quitar la foto (`DELETE`) deja `foto_key` en null y borra el archivo tras confirmar. Sin foto, responde igual (idempotente). |
| RN-8 | Si Supabase falla al subir → 503 "No se pudo guardar la foto. Inténtalo más tarde." y no cambia el perfil. |
| RN-9 | Las respuestas de usuario incluyen `fotoUrl` (URL pública) o null. |
| RN-10 | Al eliminar un usuario (administración), también se borra su foto tras confirmar. |
| RN-11 | En el encabezado, el buscador se reemplaza por el avatar (solo clientes), que enlaza a Configuración y se actualiza al instante al subir o quitar la foto. |

## Contrato de API

`PUT /api/usuarios/me/foto` (multipart, campo `foto`) → 200 `UsuarioResponse` con `fotoUrl`.
`DELETE /api/usuarios/me/foto` → 200 `UsuarioResponse` con `fotoUrl: null`.

Errores: `{"status", "mensaje"}` como en el resto de la API.

## Criterios de aceptación → pruebas

| CA | Descripción | Prueba |
|---|---|---|
| CA-1 | Subir un JPEG guarda 256×256 en el bucket y devuelve `fotoUrl` | `FotoPerfilServiceTest.subeJpegRedimensionado` |
| CA-2 | PNG con transparencia se guarda como PNG | `FotoPerfilServiceTest.pngConTransparenciaSigueSiendoPng` |
| CA-3 | Contenido que no es imagen (aunque diga `.jpg`) → 400 | `FotoPerfilServiceTest.rechazaArchivoQueNoEsImagen` |
| CA-4 | Más de 2 MB o vacío → 400 | `FotoPerfilServiceTest.rechazaArchivoGrande`, `rechazaArchivoVacio` |
| CA-5 | Cambiar la foto borra la anterior | `FotoPerfilServiceTest.cambiarFotoBorraLaAnterior` |
| CA-6 | Quitar la foto la borra y deja `fotoUrl` null | `FotoPerfilServiceTest.quitarFoto` |
| CA-7 | Falla de Supabase → 503 sin cambiar el perfil | `FotoPerfilServiceTest.falloDeStorageDevuelve503` |
| CA-8 | Configuración muestra la foto o las iniciales, valida tipo/tamaño y sube | `profile-photo.spec.ts` |
| CA-9 | El encabezado muestra el avatar en lugar del buscador | `main-header.spec.ts` |
