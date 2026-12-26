# Fuentes gratuitas

**Estado:** en desarrollo

## Requisito

El administrador puede marcar una fuente como **gratuita**. El cliente no paga por ella: solo paga la licencia si elige una distinta a la personal.

## Reglas

| ID | Regla |
|---|---|
| RN-1 | "Gratuita" es un dato de la fuente entera (`tipografia.gratuita`), no un precio 0. Un precio en cero se sigue rechazando (RF-15). |
| RN-2 | En una fuente gratuita, cada peso y la familia tienen precio base 0. El precio de familia guardado no se usa. |
| RN-3 | Total = 0 + extra de la licencia, calculado en el servidor (RF-15): una vez por peso o una vez por familia. La licencia personal no tiene costo porque su extra es 0. |
| RN-4 | Al crear una fuente gratuita o subirle archivos no se piden precios. Sus pesos quedan sin precio (`NULL`). |
| RN-5 | La marca se puede poner y quitar después. Al ponerla se conservan los precios guardados. Al quitarla, si hay pesos sin precio hay que indicar uno para ellos; también se puede indicar el precio de familia. |
| RN-6 | Un peso sin precio en una fuente que no es gratuita no se vende: nunca se entrega gratis por un dato faltante. |
| RN-7 | El cambio afecta de inmediato al catálogo y a los carritos. |
| RN-8 | El catálogo, el detalle y el carrito muestran "Gratis" en vez de "$0"; los totales sí muestran "$0". En el filtro de precio cuenta como 0. |
| RN-9 | Completar los pesos o cambiar a la familia funciona igual (RF-12 a RF-15): con una licencia de pago conviene la familia, porque se cobra una sola vez. |

## Rutas (`ADMIN`)

| Método | Ruta | Cuerpo |
|---|---|---|
| POST | `/api/admin/tipografias` | Se añade `gratuita` (opcional, `false`) |
| PATCH | `/api/admin/tipografias/{id}/gratuita` | `{gratuita, precio?, precioFamilia?}` → devuelve el detalle |
| POST | `/api/admin/tipografias/{id}/variantes` | `precio` deja de ser obligatorio si la fuente es gratuita; si llega, se ignora |

Script: `fuentes_gratuitas_postgresql.sql`.

## Criterios de aceptación → pruebas

| Regla | Prueba |
|---|---|
| RN-2, RN-3, RN-6, RN-7, RN-9 | `CarritoServiceTest` |
| RN-4 | `FontUploadServiceTest`, `TipografiaAdminServiceTest`, `admin-font-dialog.spec.ts` |
| RN-5 | `TipografiaAdminServiceTest`, `admin-font-dialog.spec.ts` |
| RN-8 | `price.spec.ts`, `font-detail-page.spec.ts` |

## Fuera de alcance

El pago y la descarga: falta definir cómo se registra una compra de $0.
