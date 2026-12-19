package com.miproyecto.backend.notificacion;

/** Envío de correos transaccionales. Las implementaciones no deben lanzar excepciones al llamador. */
public interface EmailService {
    void enviarEnlaceRecuperacion(String destinatario, String nombre, String enlace);
    void enviarAvisoCambioPassword(String destinatario, String nombre);
    /** Aviso al correo anterior cuando el usuario cambia su correo (RF-04). */
    void enviarAvisoCambioCorreo(String destinatarioAnterior, String nombre, String correoNuevoEnmascarado);
}
