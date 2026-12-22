# RF-09 · Detalle de fuente y opciones comerciales

**Estado:** en desarrollo · **Ramas:** `feature/backDetalleFuente`, `feature/frontDetalleFuente`

## Requisito

Mostrar la ficha de una fuente: artista, descripción editorial, categoría, pesos disponibles con su precio, precio por familia completa y licencias aplicables. Debe quedar clara la relación comercial de cada peso y el ahorro de comprar la familia.

Criterios: (1) al seleccionar una fuente se ve su descripción completa, artista y metadatos; (2) se listan los pesos disponibles con sus precios y las opciones de licencia.

## Reglas

| ID | Regla |
|---|---|
| RN-1 | La ficha se abre desde la tarjeta del catálogo en `/fuentes/{slug}`. Solo existe para fuentes visibles en el catálogo: publicada, con artista y categoría activos. En otro caso, 404 y "No encontramos esta fuente". |
| RN-2 | Un **peso disponible** es una variante con al menos un archivo `DISPONIBLE`. Se ordenan por grosor y, en cada grosor, normal antes que cursiva. Cada uno trae su precio y sus formatos. |
| RN-3 | **Un solo peso:** se muestra "Peso único", una muestra y su precio, sin casillas ni oferta de familia. |
| RN-4 | **Varios pesos:** oferta de familia completa y lista con casillas para elegir pesos sueltos. El pie muestra cuántos hay elegidos y su total. |
| RN-5 | La oferta de familia existe si hay 2 o más pesos disponibles y la fuente tiene `precioFamilia`. La calcula el **backend**: suma de los pesos, ahorro y porcentaje (redondeado hacia abajo, para no prometer de más). |
| RN-6 | Si la familia no cuesta menos que la suma, no se muestra ahorro ni precio tachado. |
| RN-7 | Las licencias son las `ACTIVA` de la tabla `licencia`, de menor a mayor precio extra. El extra se suma **por cada peso** o **una vez por familia**, igual que en `detalle_compra` (cada línea guarda su `precio_licencia`). |
| RN-8 | El texto de prueba se aplica a todas las muestras; vacío, se usa un texto de ejemplo. Si una muestra no carga, se avisa y se ve con la letra normal. |
| RN-9 | "Añadir al carrito" y "Comprar ahora" están en la pantalla, pero el carrito es otro requisito: por ahora avisan que aún no está disponible. |

## Ruta

`GET /api/catalogo/tipografias/{slug}` (autenticado). Conserva los campos que ya tenía y agrega `artistaInfo {id, nombre, pais, biografia, fotoUrl}`, `variantes[].formatos`, `familia {precio, sumaPesos, ahorro, porcentajeAhorro}` (o `null`) y `licencias [{id, tipo, descripcion, precioExtra}]`.

No necesita script de base de datos. Usa las licencias que haya en la tabla `licencia`; si no hay activas, la pantalla lo indica.

## Criterios de aceptación → pruebas

| CA / RN | Prueba |
|---|---|
| CA-1, RN-1 | `CatalogoDetalleTest` (ficha completa, no visible → 404), `font-detail-page.spec.ts` |
| CA-2, RN-2, RN-7 | `CatalogoDetalleTest` (disponibles, orden, formatos, licencias), `font-detail-page.spec.ts` |
| RN-3 a RN-6 | `CatalogoDetalleTest` (ahorro, sin ahorro, peso único), `font-detail-page.spec.ts` |
| RN-8, RN-9 | `font-detail-page.spec.ts` |
