# Cambiar los precios de una fuente

**Estado:** en desarrollo

## Requisito

El administrador cambia los precios de una fuente existente sin tener que subir archivos.

## Reglas

| ID | Regla |
|---|---|
| RN-1 | En "Gestionar fuente" cada peso tiene su precio editable. Con varios pesos, "Precio por peso" pone el mismo a todos. |
| RN-2 | También se cambia el precio de la familia. Si queda vacío, la fuente deja de venderse como familia completa. |
| RN-3 | Se guarda todo o nada: si un precio no es válido o un peso no es de esa fuente, no cambia ninguno. |
| RN-4 | Los precios siguen las reglas de [RF-15](RF-12-15-carrito.md): al menos 0.01 y máximo 2 decimales. En una fuente gratuita no se cambian (409). |
| RN-5 | El cambio afecta de inmediato al catálogo y a los carritos. Las compras ya creadas conservan su importe. |
| RN-6 | Subir archivos es opcional al editar. Un mismo botón guarda los precios, la marca de gratuita y los archivos. |
| RN-7 | El precio de familia es independiente: no cambia solo al cambiar los pesos. La ventana muestra cuánto suman los pesos y cuánto ahorra el cliente. Con varios pesos, la familia no puede costar menos que el más caro (400). |

## Ruta (`ADMIN`)

`PUT /api/admin/tipografias/{id}/precios` con `{pesos: [{id, precio}], precioFamilia}` → devuelve el detalle. En `pesos` van solo los que cambian; `precioFamilia` nulo quita la oferta de familia.

No necesita script de base de datos.

## Pruebas

`TipografiaAdminServiceTest`, `AdminEndpointSecurityTest` y `admin-font-dialog.spec.ts`.
