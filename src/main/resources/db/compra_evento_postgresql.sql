-- RF-17 · Historial de las compras. Sin este script la aplicación no arranca (missing table [compra_evento]). Se puede repetir.
BEGIN;
CREATE TABLE IF NOT EXISTS compra_evento (
    evento_id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    compra_id       BIGINT       NOT NULL REFERENCES compra(compra_id),
    fecha           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    estado_anterior VARCHAR(10),
    estado_nuevo    VARCHAR(10)  NOT NULL CHECK (estado_nuevo IN ('PENDIENTE', 'PAGADA', 'FALLIDA', 'CANCELADA')),
    origen          VARCHAR(10)  NOT NULL CHECK (origen IN ('TIENDA', 'WEBHOOK', 'REGRESO', 'REVISION', 'MIGRACION')),
    transaccion_id  VARCHAR(100),
    estado_pasarela VARCHAR(20),
    motivo          VARCHAR(150)
);
CREATE INDEX IF NOT EXISTS ix_compra_evento_compra ON compra_evento(compra_id, evento_id);
-- RN-5 · Cada estado de una transacción se registra una sola vez.
CREATE UNIQUE INDEX IF NOT EXISTS ux_compra_evento_transaccion ON compra_evento(transaccion_id, estado_pasarela) WHERE transaccion_id IS NOT NULL;

-- Punto de partida para las compras que ya existían.
INSERT INTO compra_evento (compra_id, estado_nuevo, origen, motivo)
SELECT c.compra_id, c.estado, 'MIGRACION', 'Estado al crear el historial'
FROM compra c WHERE NOT EXISTS (SELECT 1 FROM compra_evento e WHERE e.compra_id = c.compra_id);

-- RN-4 · Solo se agregan filas.
CREATE OR REPLACE FUNCTION compra_evento_inmutable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'El historial de compras no se puede modificar ni borrar'; END $$;
DROP TRIGGER IF EXISTS tr_compra_evento_inmutable ON compra_evento;
CREATE TRIGGER tr_compra_evento_inmutable BEFORE UPDATE OR DELETE ON compra_evento FOR EACH ROW EXECUTE FUNCTION compra_evento_inmutable();
COMMIT;
