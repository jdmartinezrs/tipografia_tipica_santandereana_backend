-- Permite registrar usuarios CLIENTE sin definir todavía su tipo de cliente.
ALTER TABLE usuario
    DROP CONSTRAINT IF EXISTS ck_usuario_cliente;
