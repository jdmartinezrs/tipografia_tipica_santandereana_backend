-- RF-16 · Pagos externos. Sin este script la aplicación no arranca (missing column [transaccion_id]). Se puede repetir.
-- No hay ninguna columna para datos de tarjeta: solo la referencia propia y el id de la transacción en la pasarela.
BEGIN;
ALTER TABLE compra ADD COLUMN IF NOT EXISTS transaccion_id VARCHAR(100);
CREATE UNIQUE INDEX IF NOT EXISTS ux_compra_referencia_pago ON compra(referencia_pago) WHERE referencia_pago IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_compra_transaccion ON compra(transaccion_id) WHERE transaccion_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS ix_compra_usuario_estado ON compra(usuario_id, estado);
COMMIT;

-- Restricciones actuales. Si alguna exige valores mayores que 0, impediría registrar compras gratuitas (RN-12).
SELECT conrelid::regclass AS tabla, conname AS restriccion, pg_get_constraintdef(oid) AS regla
FROM pg_constraint WHERE contype = 'c' AND conrelid IN ('compra'::regclass, 'detalle_compra'::regclass);
