-- RF-12 a RF-15 · Carrito de compras. Sin precios: siempre se calculan con los vigentes.
-- variante_id NULL = familia completa.
CREATE TABLE IF NOT EXISTS carrito_item (
    item_id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id     BIGINT      NOT NULL REFERENCES usuario(usuario_id) ON DELETE CASCADE,
    tipografia_id  BIGINT      NOT NULL REFERENCES tipografia(tipografia_id) ON DELETE CASCADE,
    variante_id    BIGINT      REFERENCES variante(variante_id) ON DELETE CASCADE,
    licencia_id    BIGINT      NOT NULL REFERENCES licencia(licencia_id),
    fecha_agregado TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_carrito_peso ON carrito_item(usuario_id, variante_id) WHERE variante_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_carrito_familia ON carrito_item(usuario_id, tipografia_id) WHERE variante_id IS NULL;
