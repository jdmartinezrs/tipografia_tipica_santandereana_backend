-- RF-04 · Ubicación desde CountryStateCity (guardado híbrido).
-- Ejecutar manualmente una vez sobre tipografia_tipica_santander (ddl-auto=validate no crea columnas).
-- Usa columnas nuevas (codigo_iso, indicativo_tel, codigo_externo) para no tocar columnas que ya existan,
-- como departamento.codigo (BIGINT).

-- Deshace el índice que creaba la versión anterior de este script sobre departamento.codigo, si llegó a ejecutarse.
DROP INDEX IF EXISTS ux_departamento_pais_codigo;

ALTER TABLE pais         ADD COLUMN IF NOT EXISTS indicativo_tel VARCHAR(10);
ALTER TABLE departamento ADD COLUMN IF NOT EXISTS codigo_iso     VARCHAR(10);
ALTER TABLE ciudad       ADD COLUMN IF NOT EXISTS codigo_externo BIGINT;

CREATE UNIQUE INDEX IF NOT EXISTS ux_departamento_pais_codigo_iso ON departamento (pais_id, codigo_iso) WHERE codigo_iso IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_ciudad_codigo_externo        ON ciudad (codigo_externo) WHERE codigo_externo IS NOT NULL;
CREATE INDEX IF NOT EXISTS ix_departamento_pais   ON departamento (pais_id);
CREATE INDEX IF NOT EXISTS ix_ciudad_departamento ON ciudad (departamento_id);
