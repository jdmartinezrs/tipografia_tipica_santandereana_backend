-- RF-02 · Sesiones revocables: el token de acceso lleva el id de sesión (sid) y deja de valer al cerrar sesión.
ALTER TABLE refresh_token ADD COLUMN IF NOT EXISTS sesion_id UUID;
CREATE INDEX IF NOT EXISTS ix_refresh_token_sesion ON refresh_token (sesion_id) WHERE revocado = FALSE;
