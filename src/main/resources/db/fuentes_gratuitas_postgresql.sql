-- Fuentes gratuitas (docs/specs/fuentes-gratuitas.md). Se puede repetir.
-- Los pesos de una fuente gratuita quedan sin precio (NULL); los CHECK de precios_validos_postgresql.sql no cambian.
BEGIN;
ALTER TABLE tipografia ADD COLUMN IF NOT EXISTS gratuita BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE variante   ALTER COLUMN precio DROP NOT NULL;
COMMIT;
