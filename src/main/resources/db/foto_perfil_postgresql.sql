-- RF-05 · Foto de perfil: ruta del archivo en el bucket avatares-usuarios (null = sin foto).
ALTER TABLE usuario ADD COLUMN IF NOT EXISTS foto_key VARCHAR(255);
