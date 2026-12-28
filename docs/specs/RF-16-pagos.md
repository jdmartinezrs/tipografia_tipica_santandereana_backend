# RF-16 · Procesamiento seguro de pagos externos

**Estado:** en `develop`

## Requisito

- El pago con tarjeta, PSE o Nequi se hace en una pasarela externa. La plataforma no recibe ni guarda datos de tarjetas.
- La captura de los datos financieros se delega a la pasarela.
- Las confirmaciones llegan por un webhook seguro.

**Pasarela:** Wompi (Colombia), con su [Web Checkout](https://docs.wompi.co/docs/colombia/widget-checkout-web/): el cliente paga en `checkout.wompi.co`, no en nuestro sitio.

## Reglas

| ID | Regla |
|---|---|
| RN-1 | "Ir a pagar" crea la compra en el servidor y lleva al cliente a Wompi. La plataforma no tiene ningún campo para datos de tarjeta, ni los recibe, guarda o escribe en los logs. |
| RN-2 | El importe se recalcula con el carrito vigente (RF-15) en la misma transacción que crea la compra, con la fila del cliente bloqueada. El navegador envía el total que mostró **solo para compararlo**: si cambió, responde 409 y hay que revisar el carrito. |
| RN-3 | No se puede pagar un carrito vacío (400) ni uno con productos que tengan aviso (409). |
| RN-4 | La compra guarda sus importes y el reparto entre artista y casa (60 % / 40 %, sobre lo cobrado; ver [RF-19](RF-19-cupones.md)). Un cambio de precio posterior no la altera. |
| RN-5 | La dirección de pago lleva una referencia única e impredecible, vence en 30 minutos y va firmada con SHA-256: si alguien cambia el importe, Wompi la rechaza. No incluye datos personales. |
| RN-6 | El webhook solo se atiende si su firma es válida (401 si no), comparada en tiempo constante. |
| RN-7 | Ni el webhook ni el regreso del cliente deciden el resultado: solo aportan el id de la transacción. El estado, la referencia, el importe y la moneda se consultan a Wompi de servidor a servidor. La firma no cubre la referencia, así que no basta con ella. |
| RN-8 | Una compra solo pasa a `PAGADA` si Wompi la aprobó por el **mismo importe y moneda**. Si no coinciden, no cambia y queda un error en el log. |
| RN-9 | Repetir un aviso no tiene efecto. Un rechazo atrasado no deshace una compra pagada; solo la anulación de esa misma transacción la pasa a `CANCELADA`. El historial está en [RF-17](RF-17-estado-compra.md). |
| RN-10 | Al aprobarse el pago, salen del carrito los productos comprados. Si se rechaza, el carrito queda igual. |
| RN-11 | Con un pago en proceso (por ejemplo, PSE) no se puede iniciar otro (409). Las compras sin ningún pago en Wompi (RF-17 RN-6) se cancelan al iniciar una nueva; si aun así se pagan, el pago cuenta. |
| RN-12 | Si el total es $0 (fuentes gratuitas con licencia personal), la compra queda `PAGADA` sin pasar por la pasarela. |
| RN-13 | Cada cliente solo ve sus compras (404 en otro caso). |
| RN-14 | Sin las claves de Wompi la aplicación funciona, pero pagar responde 503. Si Wompi no responde, el webhook devuelve 503 para que lo reintente. |

## Estados

| Wompi | Compra |
|---|---|
| `PENDING` | `PENDIENTE` |
| `APPROVED` | `PAGADA` |
| `DECLINED`, `ERROR` | `FALLIDA` |
| `VOIDED` | `CANCELADA` |

## Rutas

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| POST | `/api/compras` | `CLIENTE` | `{total}` mostrado. Crea la compra y devuelve `urlPago` (nula si es gratis) |
| POST | `/api/compras/confirmar` | `CLIENTE` | `{transaccionId}` con el que vuelve de Wompi. Consulta y devuelve la compra |
| GET | `/api/compras/{id}` | `CLIENTE` | Compra propia |
| POST | `/api/pagos/wompi/eventos` | Público, con firma | Webhook |
| GET | `/api/pagos/wompi/regreso` | Público | Solo desarrollo: redirige a `/carrito/resultado` |

Pantallas: `/carrito` y `/carrito/resultado`. Script: `pagos_postgresql.sql`.

## Criterios de aceptación → pruebas

| Criterio | Prueba |
|---|---|
| CA-1: el pago va a la pasarela (RN-1, RN-5) | `WompiClientTest`, `cart-page.spec.ts` |
| CA-2: ningún dato de tarjeta se guarda (RN-1) | `WompiClientTest`, `CompraControllerTest` |
| RN-2 a RN-4, RN-8 a RN-13 | `CompraServiceTest` |
| RN-6, RN-7, RN-14 | `WompiClientTest`, `PagoServiceTest`, `CompraControllerTest` |
| Resultado del pago | `payment-result-page.spec.ts` |

## Fuera de alcance

Descargas y "Mis fuentes", historial de compras, factura, reembolsos desde la plataforma.
