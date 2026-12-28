# Auditoría RF-17 · Registro y estado de la compra

**Fecha:** 2026-12-26 · **Rama:** `feature/backAuditoriaRF17` · **Base:** `develop` (`97342e7`)

## Resultado

**Corregidos los hallazgos 1, 2, 3 y 5** en esta misma rama, según [la spec](../specs/RF-17-estado-compra.md). El 4 queda para el requisito de descargas.

Lo que sigue describe lo que se encontró en `develop`: RF-17 se cumplía en parte. Registrar la orden y actualizar su estado ya funcionaba desde RF-16, y se comprobó con pagos de prueba en Wompi. Faltaba no perder pagos cuando no llega el aviso (hallazgo 1) y guardar el historial de cada compra (hallazgo 2).

| Regla o criterio | Estado | Evidencia |
|---|---|---|
| Registra la orden con sus líneas de detalle | Cumple | `CompraService.crear`; `creaLaCompraConLosImportesDelServidor` |
| Estados Pendiente, Pagada, Fallida y Cancelada | Cumple | `Compra.Estado` y la restricción `ck_compra_estado` |
| Transacciones atómicas | Cumple | `CompraAtomicidadTest`: si falla el detalle o el carrito, se deshace todo |
| CA-1: toda orden empieza en pendiente | Parcial | Las de pago sí; las gratuitas no (hallazgo 3) |
| CA-2: cambia sola a pagada o fallida | Parcial | Funciona al volver a la tienda y con el webhook; sin ninguno de los dos, no (hallazgo 1) |
| Trazabilidad absoluta | No cumple | Solo se guarda el último estado (hallazgo 2) |

## Qué está bien

- La compra, el detalle y la cancelación de la anterior van en una sola transacción. El pago y la salida del carrito, en otra.
- Si algo falla al aplicar un pago, no queda nada a medias, el webhook responde con error y Wompi lo reintenta.
- Todos los cambios bloquean antes la fila del cliente, así que dos avisos simultáneos se atienden uno por uno.
- El estado sale siempre de una consulta a Wompi. Los avisos repetidos o atrasados no deshacen una compra pagada.
- La base de datos impide estados inválidos, subtotales que no cuadran y transacciones repetidas.

## Hallazgos

### 1. Un pago aprobado puede quedar sin registrar · Alta · Corregido

El id de la transacción solo se conoce por el webhook o cuando el cliente vuelve a la tienda. Si paga y cierra la página, y el webhook no llega (Wompi lo reintenta 3 veces en 24 horas), la compra sigue `PENDIENTE` para siempre. Nada la revisa después.

Además, si ese cliente inicia otra compra, la anterior pasa a `CANCELADA` **aunque esté pagada**, porque no tiene transacción asociada, y puede pagar dos veces.

**Recomendación:** antes de cancelar, y cada pocos minutos con una tarea programada, consultar a Wompi las compras pendientes. Las que tienen transacción se consultan por id; las demás, por referencia. Pasado el plazo sin ningún pago, se cancelan. Wompi expone `GET /transactions?reference=` (responde 401 sin llave), pero no aparece en las páginas de documentación consultadas: por eso se probó con la llave de pruebas. Devuelve la lista de intentos de una compra real y una lista vacía si no hay ninguno.

**Corregido** así. Si Wompi no responde o cambia esa ruta, no se cancela ninguna compra.

### 2. No hay historial de la compra · Alta para este requisito · Corregido

`compra` guarda solo el último estado y la última transacción. Se pierde:

- El intento rechazado, si después se aprueba otro.
- Cuándo cambió cada estado y por qué (webhook, regreso del cliente o compra nueva).
- Un segundo pago de la misma compra, o uno con importe distinto: solo quedan en el log, y son justo los casos en los que hay dinero por devolver.

**Recomendación:** una tabla `compra_evento` en la que solo se agregan filas: compra, fecha, estado anterior y nuevo, transacción, origen y motivo. Se escribe en la misma transacción que el cambio y sin datos de tarjeta.

### 3. Las compras gratuitas nunca están pendientes · Media · Corregido

Se guardan directamente como `PAGADA`, y CA-1 dice "toda orden". **Recomendación:** registrarlas `PENDIENTE` y pasarlas a `PAGADA` en la misma transacción, con los dos pasos en el historial.

### 4. El detalle no conserva lo que se vendió · Media, necesario para las descargas

Los importes sí quedan fijos, pero el nombre de la fuente y el tipo de licencia se leen de sus tablas actuales: si cambian, cambia también la compra antigua. En las familias no se guarda **qué pesos incluía**: si después se agregan más, no se sabrá cuáles pagó el cliente.

**Recomendación:** guardar en el detalle el nombre y la licencia de ese momento, y los pesos de la familia. Hay que decidir si quien compró una familia recibe también los pesos que se agreguen después.

### 5. La anulación de otra transacción interrumpe un pago en proceso · Baja · Corregido

Si una compra tiene un pago en proceso y llega la anulación de una transacción distinta, pasa a `CANCELADA`. Es muy improbable, y si el pago se aprueba, vuelve a `PAGADA`. **Recomendación:** ignorar las anulaciones de otra transacción mientras haya una en proceso.

## Límites

Revisión de código y pruebas automáticas. Los hallazgos 1, 2, 3 y 5 se reprodujeron con pruebas temporales; el 4 sale de leer el código. No se probaron peticiones simultáneas contra la base real ni el webhook real de Wompi, que no puede llegar a un equipo local.
