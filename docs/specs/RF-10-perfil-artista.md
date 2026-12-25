# RF-10 · Perfil público del artista

**Estado:** en desarrollo · **Ramas:** `feature/backPerfilArtista`, `feature/frontPerfilArtista`

## Requisito

Presentar una página de perfil para cada creador tipográfico, con su fotografía, su biografía institucional y el listado de sus obras publicadas. El nombre del artista enlaza a su perfil desde cualquier ficha de fuente.

Criterio: (1) al hacer clic en el nombre de un artista se abre su perfil con foto, biografía y catálogo de fuentes asociadas.

Para que haya datos que mostrar, incluye la gestión de artistas en el panel de administración.

## Reglas del perfil público

| ID | Regla |
|---|---|
| RN-1 | El perfil está en `/artistas/{id}`. Solo existe para artistas `ACTIVO`. En otro caso, 404 y "No encontramos este artista". |
| RN-2 | Muestra foto, nombre, país y biografía. Sin foto se ven las iniciales; sin biografía se indica que aún no la tiene. |
| RN-3 | El nombre del artista enlaza a su perfil desde la tarjeta del catálogo y desde el detalle de la fuente. |
| RN-4 | "Fuentes de {nombre}" usa el mismo listado del catálogo (RF-07) limitado al artista: solo fuentes publicadas, 12 por página, búsqueda por nombre y texto de vista previa en todas las tarjetas. |

## Reglas de la administración

| ID | Regla |
|---|---|
| RN-5 | Listado paginado de 10 en 10, ordenado por nombre, con búsqueda por nombre sin distinguir tildes ni mayúsculas. Cada fila muestra nombre, cantidad de fuentes (publicadas y ocultas) y estado. |
| RN-6 | Agregar y editar usan el mismo modal: nombre completo (obligatorio, máx. 100), país (obligatorio, máx. 100), biografía (opcional, máx. 2000) y foto (opcional). |
| RN-7 | La foto se valida igual que la de perfil (RF-05): JPEG o PNG reales, máximo 2 MB y 6000 px por lado. Se vuelve a guardar a 512×512, sin metadatos, con nombre aleatorio en el bucket público `fotos-artistas`. |
| RN-8 | Datos y foto se guardan en una sola petición. Si la foto no se puede guardar, no se cambia nada (503). La foto anterior se borra después de confirmar; si la transacción falla, se borra la nueva. |
| RN-9 | En `artista.foto_url` se guarda la URL pública. Al reemplazar o quitar la foto solo se borran archivos del bucket `fotos-artistas`; una URL externa antigua no se toca. |
| RN-10 | Desactivar un artista oculta su perfil y sus fuentes del catálogo (RF-07 RN-2), sin borrar nada. Activarlo los vuelve a mostrar. |
| RN-11 | Solo `ADMIN` usa estas rutas. Las lecturas públicas antiguas `GET /api/artistas` y `/api/artistas/{id}` devuelven solo artistas activos. |

## Rutas

| Ruta | Acceso | Uso |
|---|---|---|
| `GET /api/catalogo/artistas/{id}` | Autenticado | `{id, nombre, pais, biografia, fotoUrl}` |
| `GET /api/catalogo/tipografias?artistaId=` | Autenticado | Ya existía; cada fuente agrega `artistaId` |
| `GET /api/admin/artistas/listado?q&page&size` | `ADMIN` | `{items: [{id, nombre, pais, fotoUrl, estado, totalFuentes}], page, size, totalElements, totalPages}` |
| `GET /api/admin/artistas/{id}` | `ADMIN` | Datos para editar |
| `POST /api/admin/artistas` | `ADMIN` | Multipart: `nombre`, `pais`, `biografia`, `foto` |
| `PUT /api/admin/artistas/{id}` | `ADMIN` | Igual, más `quitarFoto=true` para quitarla |
| `PATCH /api/admin/artistas/{id}/estado` | `ADMIN` | `{estado: ACTIVO \| INACTIVO}` |

`GET /api/admin/artistas` (artistas activos para el selector de fuentes) no cambia. No necesita script de base de datos.

## Criterios de aceptación → pruebas

| CA / RN | Prueba |
|---|---|
| CA-1, RN-1, RN-2, RN-4 | `ArtistaServiceTest`, `artist-page.spec.ts` |
| RN-3 | `font-card.spec.ts`, `font-detail-page.spec.ts`, `CatalogoServiceTest` |
| RN-5, RN-6, RN-10 | `ArtistaAdminServiceTest`, `artists-page.spec.ts`, `admin-artist-dialog.spec.ts` |
| RN-7 a RN-9 | `ArtistaAdminServiceTest` |
| RN-11 | `AdminArtistaControllerTest`, `ArtistaServiceTest` |
