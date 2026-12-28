# RF-23 a RF-25 · Mis fuentes, descargas y su auditoría

**Estado:** en desarrollo · Resuelve el hallazgo 4 de la [auditoría de RF-17](../auditorias/RF-17-estado-compra.md).

## Requisitos

- **RF-23:** el cliente ve en «Mis fuentes» todo lo que compró, con licencias, fechas e historial de transacciones. Solo compras pagadas.
- **RF-24:** solo se descargan archivos de compras pagadas. Un peso autoriza ese peso; una familia, los pesos que tenía al comprarla.
- **RF-25:** cada archivo descargado queda registrado con usuario, archivo, fecha y hora, e IP de origen.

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
| RN-9 | Cada archivo queda registrado en `descarga`: cliente, archivo, compra, fecha y hora, e IP. Un ZIP deja una fila por archivo. |
| RN-10 | Máximo 30 descargas por cliente cada 10 minutos (429). Un ZIP cuenta como una. |
| RN-11 | Las familias vendidas antes de este cambio se completan con los pesos cuyo primer archivo se subió antes de la compra. |
| RN-12 | El registro se guarda antes de entregar: si no se puede registrar, no hay descarga. Por eso también consta una descarga que el cliente cancele a la mitad. |
| RN-13 | La auditoría solo admite filas nuevas: la base de datos impide modificarlas o borrarlas. |
| RN-14 | La IP es un dato personal: se usa solo para seguridad y control de licencias, como informa la [política](RNF-01-tratamiento-datos.md) (sección 3), y no se muestra en «Mis fuentes». Detrás de un proxy hay que configurar `server.forward-headers-strategy=native`; si no, se guardaría la IP del proxy. |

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
| RF-25 CA-1 | `BibliotecaServiceTest`, `MisFuentesControllerTest` |

## Fuera de alcance

Actualizar una familia pagando solo la diferencia, factura y una pantalla para consultar la auditoría.
