-- RF-03 · Recuperación de contraseña.
-- Ejecutar manualmente una vez sobre tipografia_tipica_santander (ddl-auto=validate no crea tablas).
CREATE TABLE IF NOT EXISTS password_reset_token (
    password_reset_token_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id       BIGINT      NOT NULL REFERENCES usuario(usuario_id) ON DELETE CASCADE,
    token_hash       VARCHAR(64) NOT NULL UNIQUE,
    fecha_creacion   TIMESTAMPTZ NOT NULL DEFAULT now(),
    fecha_expiracion TIMESTAMPTZ NOT NULL,
    fecha_uso        TIMESTAMPTZ NULL,
    invalidado       BOOLEAN     NOT NULL DEFAULT FALSE
);
CREATE INDEX IF NOT EXISTS ix_prt_usuario    ON password_reset_token(usuario_id, fecha_creacion);
CREATE INDEX IF NOT EXISTS ix_prt_expiracion ON password_reset_token(fecha_expiracion);
