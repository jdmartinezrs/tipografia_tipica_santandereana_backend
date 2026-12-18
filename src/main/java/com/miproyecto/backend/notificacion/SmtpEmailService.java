package com.miproyecto.backend.notificacion;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

/**
 * Envío por SMTP genérico: Mailpit en desarrollo, Gmail o Resend según variables MAIL_*.
 * Asíncrono para que el tiempo de respuesta no revele si el correo existe (RN-4).
 */
@Service
public class SmtpEmailService implements EmailService {
    private static final Logger log = LoggerFactory.getLogger(SmtpEmailService.class);
    private final JavaMailSender mailSender;
    private final String remitente;
    private final long minutosExpiracion;

    public SmtpEmailService(JavaMailSender mailSender, @Value("${app.mail.from}") String remitente,
            @Value("${app.auth.reset-token-minutes:10}") long minutosExpiracion) {
        this.mailSender = mailSender; this.remitente = remitente; this.minutosExpiracion = minutosExpiracion;
    }

    @Async @Override
    public void enviarEnlaceRecuperacion(String destinatario, String nombre, String enlace) {
        String enlaceHtml = HtmlUtils.htmlEscape(enlace);
        String html = """
                <p>Hola %s,</p>
                <p>Recibimos una solicitud para restablecer la contraseña de tu cuenta en Tipografía Típica Santandereana.</p>
                <p><a href="%s">Restablecer mi contraseña</a></p>
                <p>Este enlace vence en %d minutos y solo puede usarse una vez.</p>
                <p>Si no fuiste tú, ignora este correo: tu contraseña no cambiará.</p>
                """.formatted(HtmlUtils.htmlEscape(nombre), enlaceHtml, minutosExpiracion);
        enviar(destinatario, "Restablece tu contraseña", html);
    }

    @Async @Override
    public void enviarAvisoCambioPassword(String destinatario, String nombre) {
        String html = """
                <p>Hola %s,</p>
                <p>La contraseña de tu cuenta en Tipografía Típica Santandereana se cambió correctamente y se cerraron todas tus sesiones.</p>
                <p>Si no fuiste tú, solicita de inmediato una nueva recuperación de contraseña.</p>
                """.formatted(HtmlUtils.htmlEscape(nombre));
        enviar(destinatario, "Tu contraseña fue cambiada", html);
    }

    private void enviar(String destinatario, String asunto, String html) {
        try {
            MimeMessage mensaje = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mensaje, false, StandardCharsets.UTF_8.name());
            helper.setFrom(remitente); helper.setTo(destinatario); helper.setSubject(asunto); helper.setText(html, true);
            mailSender.send(mensaje);
        } catch (MessagingException | MailException ex) {
            // No se registra el destinatario ni el enlace: el enlace contiene el token.
            log.error("No se pudo enviar el correo '{}': {}", asunto, ex.getMessage());
        }
    }
}
