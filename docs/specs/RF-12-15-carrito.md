# RF-12 a RF-15 · Carrito de compras

**Estado:** en `develop`

## Requisitos

- **RF-12 · Gestión de ítems:** el cliente agrega pesos sueltos o familias completas, cada producto con su propia licencia, y el carrito muestra claramente cada selección.
- **RF-13 · Sin cobros duplicados:** al agregar la familia completa, los pesos sueltos de esa fuente salen del carrito y los reemplaza la familia.
- **RF-14 · Sugerencia de familia:** si los pesos sueltos de una fuente suman igual o más que su familia, se invita a cambiar a la familia mostrando el ahorro.
- **RF-15 · Totales en el servidor:** el total se calcula solo en el backend, con los precios vigentes y el extra de cada licencia.

## Reglas

| ID | Regla |
|---|---|
| RN-1 | El carrito se guarda en la base de datos, uno por cliente: se conserva al cerrar sesión y es el mismo en cualquier dispositivo. Solo el rol `CLIENTE` lo usa y cada quien ve y cambia únicamente el suyo. |
| RN-2 | Un ítem es un **peso** o una **familia completa**, con una licencia activa. Solo se agrega lo que se vende en el detalle de la fuente (RF-09): visible, con archivos disponibles y, para la familia, con oferta de familia. |
| RN-3 | No hay cantidades. Agregar un peso o una familia que ya está solo cambia su licencia. |
| RN-4 | La licencia se puede cambiar en cada ítem sin afectar a los demás. |
| RN-5 | (RF-13) Agregar la familia elimina los pesos sueltos de esa fuente en la misma transacción. Si la familia ya está, no se pueden agregar sus pesos (409). |
| RN-6 | (RF-14) Se sugiere la familia cuando la suma de los **precios de los pesos**, sin licencias, es igual o mayor que el precio de la familia. En el detalle de la fuente el aviso sale junto a los pesos, con el botón "Llevar la familia"; ahí también aparece si la familia resulta más barata al sumar las licencias. |
| RN-7 | Al aceptar la sugerencia, la familia toma la licencia **de mayor precio** entre las de esos pesos, para no perder permisos de uso. El ahorro mostrado incluye las licencias. |
| RN-8 | (RF-15) Subtotal = precio vigente + extra de la licencia: una vez **por cada peso** o una vez **por familia** (RF-09 RN-7). No se guardan precios en el carrito y la API no los recibe; si llegan, se ignoran. |
| RN-9 | Si un ítem deja de venderse o su licencia se desactiva, sigue en el carrito con un aviso y no suma al total. |
| RN-10 | "Ir a pagar" es otro requisito: por ahora avisa que aún no está disponible. |
| RN-11 | Las peticiones simultáneas de un mismo cliente se atienden una por una (bloqueo de su fila) e índices únicos impiden duplicados. |
| RN-12 | Si los pesos sueltos de una fuente llegan a ser **todos** los que están a la venta, juntos o uno por uno, el servidor los convierte en la familia completa, con la licencia de mayor precio entre ellos. No se convierte si la fuente no tiene oferta de familia o si la familia cuesta más que los pesos por separado. El detalle de la fuente muestra ese mismo total. |
| RN-13 | Si todo lo elegido en el detalle ya está en el carrito, no se añade de nuevo: se abre la ventana "Ya está en tu carrito". La ventana solo avisa: no cambia la licencia, que se cambia en el carrito. Un peso incluido en una familia del carrito también cuenta como agregado. "Comprar ahora" abre el carrito sin ventana, salvo para un peso ya incluido en la familia. |
| RN-14 | Quitar un producto no pide confirmación: un aviso fijo abajo ofrece "Deshacer" durante 8 segundos (se detienen con el puntero o el foco encima). Deshacer lo vuelve a agregar con los mismos pesos y licencia, a precio vigente. No se ofrece si el producto ya no está a la venta. |

## Rutas (`CLIENTE`)

Todas devuelven el carrito completo recalculado.

| Método | Ruta | Cuerpo |
|---|---|---|
| GET | `/api/carrito` | — |
| POST | `/api/carrito/items` | `{tipografiaId, licenciaId, varianteIds: [..]}` o `{tipografiaId, licenciaId, familia: true}` |
| PATCH | `/api/carrito/items/{id}` | `{licenciaId}` |
| DELETE | `/api/carrito/items/{id}` | — |

Script: `carrito_postgresql.sql` (tabla `carrito_item`).

## Criterios de aceptación → pruebas

| Requisito | Prueba |
|---|---|
| RF-12 (RN-1 a RN-4) | `CarritoServiceTest`, `CarritoControllerTest`, `cart-page.spec.ts`, `font-detail-page.spec.ts` |
| RF-13 (RN-5, RN-12) | `CarritoServiceTest`, `font-detail-page.spec.ts` |
| RF-14 (RN-6, RN-7) | `CarritoServiceTest`, `cart-page.spec.ts` |
| RF-15 (RN-8, RN-9) | `CarritoServiceTest`, `CarritoControllerTest` (ignora precios enviados) |
