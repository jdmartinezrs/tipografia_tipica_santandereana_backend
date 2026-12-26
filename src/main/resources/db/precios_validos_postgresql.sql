-- RF-15 · Ningún precio puede quedar en cero ni negativo, aunque se cambie a mano en la base.
-- precio_familia NULL = la fuente no se vende como familia. El extra de una licencia sí puede ser 0.
-- Se puede repetir. Si falla, no cambia nada: hay un precio inválido. Para encontrarlo:
--   SELECT variante_id, precio FROM variante WHERE precio <= 0;
--   SELECT tipografia_id, nombre, precio_familia FROM tipografia WHERE precio_familia <= 0;
--   SELECT licencia_id, tipo, precio_extra FROM licencia WHERE precio_extra < 0;
BEGIN;
ALTER TABLE variante   DROP CONSTRAINT IF EXISTS ck_variante_precio_positivo;
ALTER TABLE variante   ADD  CONSTRAINT ck_variante_precio_positivo CHECK (precio > 0);
ALTER TABLE tipografia DROP CONSTRAINT IF EXISTS ck_tipografia_precio_familia_positivo;
ALTER TABLE tipografia ADD  CONSTRAINT ck_tipografia_precio_familia_positivo CHECK (precio_familia > 0);
ALTER TABLE licencia   DROP CONSTRAINT IF EXISTS ck_licencia_precio_extra_no_negativo;
ALTER TABLE licencia   ADD  CONSTRAINT ck_licencia_precio_extra_no_negativo CHECK (precio_extra >= 0);
COMMIT;
