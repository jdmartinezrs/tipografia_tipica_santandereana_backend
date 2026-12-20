-- RF-06 · Cierre de sesión por inactividad: última actividad de cada sesión (null = usar fecha_creacion).
ALTER TABLE refresh_token ADD COLUMN IF NOT EXISTS ultima_actividad TIMESTAMPTZ;
