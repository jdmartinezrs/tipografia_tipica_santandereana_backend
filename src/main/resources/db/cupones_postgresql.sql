-- RF-19 · Cupones, y reparto 60/40. Sin este script la aplicación no arranca (missing table [carrito_cupon]). Se puede repetir.
BEGIN;
CREATE TABLE IF NOT EXISTS cupon (
    cupon_id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    codigo             VARCHAR(30)   NOT NULL CONSTRAINT ux_cupon_codigo UNIQUE CHECK (codigo ~ '^[A-Z0-9-]{3,30}$'),
    tipo               VARCHAR(10)   NOT NULL CHECK (tipo IN ('PORCENTAJE', 'FIJO')),
    valor              NUMERIC(12,2) NOT NULL CHECK (valor > 0),
    fecha_inicio       DATE          NOT NULL,
    fecha_fin          DATE,
    limite_total       INTEGER       CHECK (limite_total > 0),
    limite_por_cliente INTEGER       CHECK (limite_por_cliente > 0),
    activo             BOOLEAN       NOT NULL DEFAULT TRUE,
    CONSTRAINT ck_cupon_porcentaje CHECK (tipo <> 'PORCENTAJE' OR valor <= 100),
    CONSTRAINT ck_cupon_fechas CHECK (fecha_fin >= fecha_inicio)
);
-- Sin filas = aplica a todo el carrito.
CREATE TABLE IF NOT EXISTS cupon_tipografia (
    cupon_id      BIGINT NOT NULL REFERENCES cupon(cupon_id),
    tipografia_id BIGINT NOT NULL REFERENCES tipografia(tipografia_id),
    PRIMARY KEY (cupon_id, tipografia_id)
);
CREATE TABLE IF NOT EXISTS carrito_cupon (
    usuario_id BIGINT PRIMARY KEY REFERENCES usuario(usuario_id) ON DELETE CASCADE,
    cupon_id   BIGINT NOT NULL REFERENCES cupon(cupon_id)
);
ALTER TABLE compra ADD COLUMN IF NOT EXISTS cupon_id     BIGINT REFERENCES cupon(cupon_id);
ALTER TABLE compra ADD COLUMN IF NOT EXISTS cupon_codigo VARCHAR(30);
ALTER TABLE compra ADD COLUMN IF NOT EXISTS descuento    NUMERIC(12,2) NOT NULL DEFAULT 0;
CREATE INDEX IF NOT EXISTS ix_compra_cupon ON compra(cupon_id, estado) WHERE cupon_id IS NOT NULL;

-- El subtotal es lo que se cobra: descuenta la parte del cupón.
ALTER TABLE detalle_compra ADD COLUMN IF NOT EXISTS descuento NUMERIC(12,2) NOT NULL DEFAULT 0;
ALTER TABLE detalle_compra DROP CONSTRAINT IF EXISTS ck_dc_subtotal;
ALTER TABLE detalle_compra ADD  CONSTRAINT ck_dc_subtotal CHECK (subtotal = precio_base + precio_licencia - descuento);
ALTER TABLE detalle_compra DROP CONSTRAINT IF EXISTS ck_dc_descuento;
ALTER TABLE detalle_compra ADD  CONSTRAINT ck_dc_descuento CHECK (descuento >= 0 AND subtotal >= 0);
-- Reparto para las ventas nuevas; las anteriores conservan su porcentaje.
ALTER TABLE detalle_compra ALTER COLUMN porcentaje_artista SET DEFAULT 60.00;
COMMIT;
