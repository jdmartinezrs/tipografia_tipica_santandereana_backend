# RF-23 y RF-24 · Mis fuentes y descargas

**Estado:** en desarrollo · Resuelve el hallazgo 4 de la [auditoría de RF-17](../auditorias/RF-17-estado-compra.md).

## Requisitos

- **RF-23:** el cliente ve en «Mis fuentes» todo lo que compró, con licencias, fechas e historial de transacciones. Solo compras pagadas.
- **RF-24:** solo se descargan archivos de compras pagadas. Un peso autoriza ese peso; una familia, los pesos que tenía al comprarla.

## Reglas

| ID | Regla |
|---|---|
| RN-1 | «Mis fuentes» y el historial muestran solo compras `PAGADA` del propio cliente. |
| RN-2 | Al crear la compra se guardan los pesos exactos de cada producto (`detalle_compra_peso`). Es el momento en que se fija el precio. |
| RN-3 | Se descargan solo los pesos guardados en esa compra. Los que se agreguen después a la familia no se incluyen: la pantalla avisa de que existen y hay que comprarlos aparte. |
| RN-4 | En cada descarga el servidor comprueba de nuevo que la compra sea del cliente (404 si no) y que esté pagada (403). Si un pago se anula, la descarga se bloquea sola. |
| RN-5 | Un archivo que no pertenece a los pesos comprados se rechaza (403), aunque sea de la misma fuente. |
| RN-6 | Los archivos salen por el servidor, nunca con un enlace al almacenamiento: no hay una dirección que se pueda compartir. |
| RN-7 | Se descarga un archivo suelto o todo el producto en ZIP. Incluye los formatos que tenga ese peso hoy, también los corregidos después. |
| RN-8 | Lo comprado se sigue descargando aunque la fuente se oculte del catálogo. |
| RN-9 | Cada archivo entregado queda registrado en `descarga` (cliente, archivo, compra y fecha). No se guarda la IP. |
| RN-10 | Máximo 30 descargas por cliente cada 10 minutos (429). Un ZIP cuenta como una. |
| RN-11 | Las familias vendidas antes de este cambio se completan con los pesos cuyo primer archivo se subió antes de la compra. |

## Rutas (`CLIENTE`)

| Método | Ruta | Respuesta |
|---|---|---|
| GET | `/api/mis-fuentes` | Compras pagadas, de la más reciente a la más antigua, con sus productos, pesos y archivos |
| GET | `/api/mis-fuentes/{detalleId}/descarga?archivo={id}` | El archivo; sin `archivo`, un ZIP con todo el producto |

Script: `mis_fuentes_postgresql.sql`.

## Criterios de aceptación → pruebas

| Criterio | Prueba |
|---|---|
| RF-23 CA-1 | `BibliotecaServiceTest`, `my-fonts-page.spec.ts` |
| RF-24 CA-1 (bloqueo sin pago) | `BibliotecaServiceTest`, `MisFuentesControllerTest` |
| RF-24 CA-2 (pesos históricos) | `CompraServiceTest`, `BibliotecaServiceTest` |

## Fuera de alcance

Actualizar una familia pagando solo la diferencia, factura y RF-25.
