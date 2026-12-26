# Auditoría RF-15 · Cálculo de totales en el servidor

**Fecha:** 2026-12-25 · **Rama:** `feature/backAuditoriaTotales` · **Base:** `develop` (`a64ab17`)

## Resultado

**El carrito cumple RF-15:** el total sale solo del servidor y ninguna de las manipulaciones probadas lo cambió.
**El criterio queda parcial** porque habla del "valor final a pagar" y el pago aún no existe (hallazgo 1).

| Regla o criterio | Estado | Evidencia |
|---|---|---|
| Precio base vigente + extra de licencia, en el backend | Cumple | `CarritoService.linea` y `calcular`; `elTotalUsaLosPreciosVigentes` |
| Ignora los importes que envía el cliente | Cumple | `CarritoItemRequest` y `CarritoLicenciaRequest` solo tienen identificadores; `CarritoManipulacionTest` |
| Integridad del cálculo | Cumple | `BigDecimal`, sin precios guardados en `carrito_item`, bloqueo por cliente e índices únicos |
| Valor final **a pagar** calculado por el servidor | Pendiente | No hay pago: `Compra` y `DetalleCompra` son solo entidades |

## Manipulaciones probadas

`CarritoManipulacionTest` va de la petición HTTP al total con el servicio real; solo se simula la base de datos.

| Intento | Respuesta |
|---|---|
| Enviar `precio`, `subtotal`, `total`, `descuento`, `precioExtra`, `resumen`… al agregar un peso o la familia | Se ignoran; total correcto |
| Lo mismo al cambiar la licencia, o como parámetros de la URL | Se ignoran; total correcto |
| Enviar `usuarioId` o `itemId` ajenos en el cuerpo | Se ignoran; manda el usuario del token |
| Repetir el mismo peso | Se cobra una vez |
| Peso que no es de la fuente, licencia inexistente, nula o con precio propio, familia y pesos a la vez | 400 y no se guarda nada |
| Escribir el total en `/api/carrito` | 405 |
| Cambiar precios del catálogo con una cuenta de cliente | 403 |

El uso de ítems de otro cliente (404) ya lo cubría `CarritoServiceTest`.

## Hallazgos

### 1. El pago todavía no existe · Alta para el próximo requisito

Cuando se implemente, debe:

- Recalcular con `CarritoService` dentro de la misma transacción que crea la compra, con la fila del cliente bloqueada. No recibir el total del cliente ni reutilizar el que se mostró.
- Rechazar la compra si algún producto tiene `aviso`. Hoy esos productos no suman, así que se podría cobrar un carrito incompleto; el botón deshabilitado del frontend no basta.
- Avisar y pedir confirmación si el total cambió desde que el cliente lo vio.
- Guardar los importes en `detalle_compra` (`precio_base`, `precio_licencia`, `subtotal`), para que un cambio de precio no altere compras hechas.
- Comprobar que el importe y la moneda confirmados por la pasarela coinciden con la compra.

### 2. La API de administración acepta un precio que quedaría en cero · Baja · Corregido

`TipografiaAdminCreateRequest.precioFamilia` y `FontUploadService` (`precio` y `precios`) exigen que sea mayor que cero, pero no limitan los decimales. Las entidades declaran las columnas con 2 decimales: PostgreSQL redondearía `0.004` a `0.00` y la fuente quedaría gratis; `19.999` se guardaría como `20.00`. El formulario de administración ya exige máximo 2 decimales y al menos `0.01`, así que solo ocurre si un administrador llama a la API directamente. `TipografiaRequest` sí está bien (`@DecimalMin("0.01") @Digits(integer = 10, fraction = 2)`).

**Corregido:** las dos entradas exigen al menos `0.01`, máximo 10 enteros y 2 decimales (400 si no). Pruebas: `FontUploadServiceTest` y `TipografiaAdminCreateRequestTest`.

### 3. El extra de las licencias no tiene validación conocida · Media · Corregido con script

Las licencias no tienen pantalla ni API: su precio se cambia directamente en la base de datos. El cálculo suma lo que encuentre, y un extra negativo bajaría el total. El esquema inicial no está en el repositorio, así que no se pudo comprobar si hay restricciones.

**Corregido:** `precios_validos_postgresql.sql`, con `CHECK (precio_extra >= 0)` en `licencia`, y `CHECK (precio > 0)` y `CHECK (precio_familia > 0)` en `variante` y `tipografia`. Aplicado sin errores en la base de desarrollo, que no tenía precios inválidos; hay que ejecutarlo en cada base nueva.

### 4. Los cambios de precio no se avisan · Baja

El carrito usa siempre el precio vigente, como pide el requisito, pero si sube desde que el cliente agregó la fuente, no se le informa.

### 5. El detalle de la fuente calcula su propio total · Informativo

`font-detail-page.ts` suma en el navegador para mostrar un estimado mientras se eligen pesos. No se envía al servidor ni afecta al cobro. El carrito muestra únicamente los valores del servidor.

## Decisión: fuentes gratuitas (requisito futuro)

Una fuente gratis se marcará con un dato propio ("Fuente gratuita"), no con precio 0 a secas, para que un 0 por error se siga rechazando. Ese requisito cambiará las restricciones de `precios_validos_postgresql.sql` a "precio mayor que cero **o** fuente gratuita". Por definir: si la licencia comercial se cobra, si la compra de $0 se registra y si se puede regalar un solo peso.

## Límites

Revisión de código y pruebas automáticas. El cálculo no se probó contra la base de datos real ni con peticiones simultáneas reales.
