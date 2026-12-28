-- RF-24 · Pesos exactos de cada venta. Sin este script la aplicación no arranca (missing table [detalle_compra_peso]). Se puede repetir.
BEGIN;
CREATE TABLE IF NOT EXISTS detalle_compra_peso (
    detalle_id  BIGINT NOT NULL REFERENCES detalle_compra(detalle_id),
    variante_id BIGINT NOT NULL REFERENCES variante(variante_id),
    PRIMARY KEY (detalle_id, variante_id)
);

-- Ventas anteriores: el peso comprado o, en las familias, los que ya tenían archivo en ese momento.
INSERT INTO detalle_compra_peso (detalle_id, variante_id)
SELECT d.detalle_id, v.variante_id
FROM detalle_compra d
JOIN compra c ON c.compra_id = d.compra_id
JOIN variante v ON CASE WHEN d.es_familia THEN v.tipografia_id = d.tipografia_id
                        AND EXISTS (SELECT 1 FROM font_file f WHERE f.variante_id = v.variante_id AND f.fecha_subida <= c.fecha)
                   ELSE v.variante_id = d.variante_id END
WHERE NOT EXISTS (SELECT 1 FROM detalle_compra_peso p WHERE p.detalle_id = d.detalle_id);
COMMIT;

-- Revisión: debe salir vacío. Una fila es una venta sin pesos reconocidos.
SELECT d.detalle_id, d.compra_id, d.tipografia_id FROM detalle_compra d
WHERE NOT EXISTS (SELECT 1 FROM detalle_compra_peso p WHERE p.detalle_id = d.detalle_id);
