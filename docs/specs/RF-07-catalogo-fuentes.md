# RF-07 · Listado, búsqueda y filtrado de fuentes publicadas

**Estado:** en desarrollo · **Ramas:** `feature/backFiltrosCatalogo`, `feature/frontFiltrosCatalogo`

## Requisito

Los usuarios consultan las fuentes publicadas en un listado paginado, con búsqueda por nombre y filtros combinables.

Criterios: (1) máximo 12 registros por página con navegación fluida; (2) la búsqueda y los filtros devuelven resultados precisos; (3) sin coincidencias, el sistema lo informa sin errores.

## Qué ya existía

- `GET /api/catalogo/tipografias?q=&page=&size=` paginaba **en la base de datos** (`LIMIT/OFFSET` con conteo aparte) y solo devolvía fuentes publicadas, con artista y categoría activos y al menos una vista previa.
- El frontend pedía 12 por página y buscaba por nombre con espera de 300 ms.
- **Faltaba:** filtros por categoría, artista y rango de precio; el backend aceptaba hasta 50 por página; la búsqueda distinguía tildes; el mensaje sin resultados no distinguía si había filtros.

## Reglas

| ID | Regla |
|---|---|
| RN-1 | Máximo **12** fuentes por página aunque se pida más; la paginación y el conteo se hacen en la base de datos. `page` < 0 o `size` < 1 → 400. |
| RN-2 | Solo fuentes **publicadas**, con artista activo, categoría activa y al menos una vista previa. Una fuente oculta nunca aparece, ni en el listado ni en los filtros. |
| RN-3 | **Búsqueda por nombre:** contiene el texto, sin distinguir mayúsculas ni tildes ("arbol" encuentra "Árbol"); `%` y `_` se buscan como texto. Máximo 100 caracteres. |
| RN-4 | **Filtros:** `categoriaId`, `artistaId`, `precioMin` y `precioMax`, solos o combinados con la búsqueda (se cumplen todos a la vez). |
| RN-5 | El rango de precio se aplica al **"Desde"** de la tarjeta (el precio más bajo de sus variantes); ambos extremos se incluyen. Precio negativo o `precioMin` > `precioMax` → 400. |
| RN-6 | `GET /api/catalogo/filtros` devuelve las categorías y artistas que tienen fuentes publicadas, y el precio mínimo y máximo, para armar los filtros. |
| RN-7 | Sin coincidencias se responde 200 con lista vacía. El frontend muestra "No encontramos fuentes con esos criterios" y un botón para limpiar los filtros (o "Aún no hay fuentes publicadas" si no hay filtros). |
| RN-8 | Cambiar la búsqueda o un filtro vuelve a la página 1; el texto de vista previa no consulta al servidor; una consulta nueva cancela la anterior. |

## Rutas

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| GET | `/api/catalogo/tipografias?q=&categoriaId=&artistaId=&precioMin=&precioMax=&page=0&size=12` | Autenticado | Listado filtrado |
| GET | `/api/catalogo/filtros` | Autenticado | `{categorias, artistas, precioMin, precioMax}` |

## Criterios de aceptación → pruebas

| CA / RN | Prueba |
|---|---|
| CA-1, RN-1 | `CatalogoServiceTest.limitaA12PorPagina`, `fonts-page.spec.ts` (12 por página, paginación) |
| CA-2, RN-3 a RN-5 | `CatalogoServiceTest.combinaBusquedaYFiltros`, `buscaSinTildes…`, `rechazaRangoDePrecioInvalido`; `catalog.service.spec.ts` |
| CA-3, RN-7 | `CatalogoServiceTest.sinCoincidenciasDevuelveListaVacia`, `fonts-page.spec.ts` (mensaje y limpiar filtros) |
| RN-6 | `CatalogoServiceTest.opcionesDeFiltros` |
