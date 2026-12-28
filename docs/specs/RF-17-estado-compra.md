# RF-17 · Registro y actualización del estado de compra

**Estado:** en desarrollo · Completa a [RF-16](RF-16-pagos.md). Origen: [auditoría](../auditorias/RF-17-estado-compra.md).

## Requisito

- Cada orden se registra con sus líneas de detalle y su estado: Pendiente, Pagada, Fallida o Cancelada.
- El estado se actualiza con la confirmación de la pasarela.
- Trazabilidad absoluta, con transacciones atómicas.

## Reglas

| ID | Regla |
|---|---|
| RN-1 | Toda orden se guarda como `PENDIENTE`, también las gratuitas. Estas pasan a `PAGADA` en la misma transacción. |
| RN-2 | Cada cambio de estado deja una fila en `compra_evento`: estado anterior y nuevo, transacción y estado en Wompi, origen, motivo y fecha. Se escribe en la misma transacción que el cambio: o quedan los dos o ninguno. |
| RN-3 | También quedan registrados los avisos que no cambian la compra: rechazos anteriores, un segundo pago o un importe distinto. |
| RN-4 | El historial solo crece: la base de datos rechaza modificarlo o borrarlo. No guarda datos de tarjeta. |
| RN-5 | Cada estado de una transacción se procesa una sola vez, sin importar cuántas veces llegue el aviso. |
| RN-6 | Antes de iniciar otra compra se buscan en Wompi, por referencia, los pagos de las pendientes. Si una ya estaba pagada, se registra y responde 409 para que el cliente revise su carrito. |
| RN-7 | Cada 5 minutos se revisan las compras pendientes con más de 2 minutos, y las fallidas o canceladas de las últimas 2 horas, por si se pagaron después. |
| RN-8 | Una compra sin ningún pago en Wompi se cancela 1 hora después de crearse (el enlace vence a los 30 minutos). |
| RN-9 | Si Wompi no responde, no se cancela nada: se intenta en la siguiente revisión. |
| RN-10 | La anulación de una transacción no interrumpe el pago en proceso de otra. |

**Orígenes:** `TIENDA` (creación, compra gratuita o reemplazo), `WEBHOOK`, `REGRESO` (el cliente vuelve de Wompi), `REVISION` (consulta propia) y `MIGRACION` (compras anteriores a este requisito).

Script: `compra_evento_postgresql.sql`. Intervalo de revisión: `app.wompi.revision-ms`.

## Criterios de aceptación → pruebas

| Criterio | Prueba |
|---|---|
| CA-1: estado inicial pendiente (RN-1) | `CompraServiceTest` |
| CA-2: cambio automático (RN-5 a RN-10) | `CompraServiceTest`, `PagoServiceTest`, `WompiClientTest` |
| Trazabilidad (RN-2, RN-3) | `CompraServiceTest` |
| Transacciones atómicas (RN-2) | `CompraAtomicidadTest` |

## Fuera de alcance

Pantalla de historial, reembolsos y conservar los pesos de una familia vendida (se hará con las descargas).
