# RF-19 · Aplicación de cupones y promociones

**Estado:** en desarrollo · Cambia el cálculo de [RF-15](RF-12-15-carrito.md) y [RF-16](RF-16-pagos.md).

## Requisito

- El cliente aplica en el carrito un cupón válido sobre el valor total o sobre productos específicos.
- Antes de recalcular se comprueban la vigencia, los límites de uso y a qué productos aplica.

## Reglas

| ID | Regla |
|---|---|
| RN-1 | Un cupón descuenta un **porcentaje** (hasta 100 %) o un **valor fijo** en pesos, sobre todo el carrito o solo sobre las fuentes elegidas por el administrador. |
| RN-2 | El descuento se calcula sobre fuente y licencia, después del ahorro por familia. Se redondea a pesos enteros y nunca supera el valor de los productos a los que aplica. Un valor fijo se descuenta una sola vez por compra. |
| RN-3 | Un solo cupón por carrito. Aplicar otro válido reemplaza al anterior; si el nuevo no es válido, se conserva el que estaba. |
| RN-4 | Se valida: activo, vigente (ambos días incluidos, hora de Colombia), con usos disponibles en total y por cliente, y con al menos un producto al que aplique. |
| RN-5 | Se vuelve a validar cada vez que se calcula el carrito y al crear la compra. Si dejó de servir, el carrito lo avisa y no descuenta. |
| RN-6 | Cuentan como uso las compras `PAGADA` y, para el límite total, también las `PENDIENTE` de otros clientes. Una compra fallida o cancelada libera el uso. |
| RN-7 | Al crear la compra se bloquea el cupón, así que dos clientes no pueden tomar a la vez el último uso. |
| RN-8 | La API solo recibe el código: los descuentos los calcula el servidor. |
| RN-9 | Un código inexistente y uno desactivado dan la misma respuesta. Tras 10 códigos no válidos en 15 minutos, el cliente recibe 429. |
| RN-10 | La compra guarda el código y el descuento, y cada línea su parte. Cambiar el cupón después no altera las ventas. Al pagarse, el cupón sale del carrito. |
| RN-11 | El reparto con el artista se calcula sobre lo cobrado: ambos asumen el descuento en proporción. |
| RN-12 | Si el cupón cubre todo, la compra queda `PAGADA` sin pasar por la pasarela, como las gratuitas. |
| RN-13 | El administrador crea, edita, activa y desactiva cupones. No se borran y el código no se puede cambiar. |

**Reparto:** desde este cambio es **60 % artista y 40 % casa**. Las ventas anteriores conservan el porcentaje con el que se registraron.

## Rutas

| Método | Ruta | Acceso | Cuerpo |
|---|---|---|---|
| POST | `/api/carrito/cupon` | `CLIENTE` | `{codigo}`; devuelve el carrito recalculado |
| DELETE | `/api/carrito/cupon` | `CLIENTE` | — |
| GET | `/api/admin/cupones?q=&page=0&size=10` | `ADMIN` | — |
| POST | `/api/admin/cupones` | `ADMIN` | `{codigo, tipo, valor, inicio, fin, limiteTotal, limitePorCliente, tipografiaIds}` |
| PUT | `/api/admin/cupones/{id}` | `ADMIN` | Igual |
| PATCH | `/api/admin/cupones/{id}/estado` | `ADMIN` | `{activo}` |

`tipografiaIds` vacío = todo el carrito. `fin` y los límites son opcionales (sin límite).

Script: `cupones_postgresql.sql`.

## Criterio de aceptación → pruebas

| Regla | Prueba |
|---|---|
| CA-1, RN-1 a RN-6, RN-9 | `CuponServiceTest`, `CarritoServiceTest`, `cart-page.spec.ts` |
| RN-7, RN-10 a RN-12 | `CompraServiceTest` |
| RN-8 y permisos | `CarritoControllerTest`, `AdminCuponControllerTest` |
| RN-13 | `CuponAdminServiceTest`, `coupons-page.spec.ts`, `admin-coupon-dialog.spec.ts` |

## Fuera de alcance

Combinar cupones, cupones personales o de primera compra, y promociones automáticas sin código.
