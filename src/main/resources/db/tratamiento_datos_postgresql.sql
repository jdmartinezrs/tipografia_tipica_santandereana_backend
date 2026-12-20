-- RNF-01 · Tratamiento de datos personales: prueba de cada autorización (filas que nunca se modifican).
CREATE TABLE IF NOT EXISTS consentimiento (
    consentimiento_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id        BIGINT       NOT NULL REFERENCES usuario(usuario_id) ON DELETE CASCADE,
    tipo              VARCHAR(20)  NOT NULL CHECK (tipo IN ('TRATAMIENTO', 'MARKETING')),
    version_politica  VARCHAR(20)  NOT NULL,
    aceptado          BOOLEAN      NOT NULL,
    fecha             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    ip                VARCHAR(45),
    user_agent        VARCHAR(255)
);
CREATE INDEX IF NOT EXISTS ix_consentimiento_usuario ON consentimiento(usuario_id, tipo, fecha DESC);
