package com.miproyecto.backend.notificacion;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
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
        String html = EmailTemplates.recuperacion(nombre, enlace, minutosExpiracion);
        String texto = """
                Hola %s,

                Recibimos una solicitud para restablecer la contraseña de tu cuenta en Tipografía Típica de Santander.
                Abre este enlace para crear una contraseña nueva (vence en %d minutos y solo funciona una vez):

                %s

                Si no fuiste tú, ignora este correo: tu contraseña no cambiará.
                """.formatted(nombre, minutosExpiracion, enlace);
        enviar(destinatario, "Restablece tu contraseña", texto, html);
    }

    @Async @Override
    public void enviarAvisoCambioPassword(String destinatario, String nombre) {
        String html = EmailTemplates.avisoCambio(nombre);
        String texto = """
                Hola %s,

                La contraseña de tu cuenta en Tipografía Típica de Santander se cambió correctamente y cerramos todas tus sesiones.
                Si no fuiste tú, solicita de inmediato una nueva recuperación de contraseña.
                """.formatted(nombre);
        enviar(destinatario, "Tu contraseña fue cambiada", texto, html);
    }

    @Async @Override
    public void enviarAvisoCambioCorreo(String destinatarioAnterior, String nombre, String correoNuevoEnmascarado) {
        String html = EmailTemplates.avisoCambioCorreo(nombre, correoNuevoEnmascarado);
        String texto = """
                Hola %s,

                El correo de tu cuenta en Tipografía Típica de Santander se cambió a %s.
                Desde ahora los avisos y la recuperación de contraseña llegarán a esa dirección.
                Si no fuiste tú, escríbenos de inmediato para recuperar tu cuenta.
                """.formatted(nombre, correoNuevoEnmascarado);
        enviar(destinatarioAnterior, "El correo de tu cuenta fue cambiado", texto, html);
    }

    private void enviar(String destinatario, String asunto, String texto, String html) {
        try {
            MimeMessage mensaje = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mensaje, true, StandardCharsets.UTF_8.name());
            helper.setFrom(remitente, "Tipografía Típica de Santander");
            helper.setTo(destinatario); helper.setSubject(asunto); helper.setText(texto, html);
            // El logo viaja dentro del correo (CID): no depende de un servidor público. Debe ir después de setText.
            helper.addInline(EmailTemplates.LOGO_CID, new ClassPathResource(EmailTemplates.LOGO_RECURSO), "image/png");
            mailSender.send(mensaje);
        } catch (MessagingException | MailException | java.io.UnsupportedEncodingException ex) {
            // No se registra el destinatario ni el enlace: el enlace contiene el token.
            log.error("No se pudo enviar el correo '{}': {}", asunto, ex.getMessage());
        }
    }

    /** Plantillas HTML con estilos en línea y tablas (lo que soportan Gmail, Outlook y móviles). */
    static final class EmailTemplates {
        static final String LOGO_CID = "logo";
        static final String LOGO_RECURSO = "email/logo.png";
        private static final String MORADO = "#2c1d3a", DORADO = "#FFD556", CREMA = "#FFF1A8", TEXTO = "#2a1a05";

        private EmailTemplates() {}

        static String recuperacion(String nombre, String enlace, long minutos) {
            String url = HtmlUtils.htmlEscape(enlace);
            String cuerpo = """
                    <p style="margin:0 0 16px">Hola <strong>%s</strong>,</p>
                    <p style="margin:0 0 24px">Recibimos una solicitud para restablecer la contraseña de tu cuenta. Haz clic en el botón para crear una nueva.</p>
                    <table role="presentation" cellpadding="0" cellspacing="0" style="margin:0 auto 24px">
                      <tr><td style="border-radius:999px;background:%s">
                        <a href="%s" style="display:inline-block;padding:14px 32px;font-family:Arial,Helvetica,sans-serif;font-size:16px;font-weight:bold;color:%s;text-decoration:none;border-radius:999px">Restablecer mi contraseña</a>
                      </td></tr>
                    </table>
                    <p style="margin:0 0 8px;font-size:14px">⏱ Este enlace vence en <strong>%d minutos</strong> y solo puede usarse una vez.</p>
                    <p style="margin:0 0 24px;font-size:14px">Si no fuiste tú, ignora este correo: tu contraseña no cambiará.</p>
                    <p style="margin:0;font-size:12px;color:#5c4a2a">¿El botón no funciona? Copia y pega este enlace en tu navegador:<br>
                      <a href="%s" style="color:%s;word-break:break-all">%s</a></p>
                    """.formatted(HtmlUtils.htmlEscape(nombre), MORADO, url, CREMA, minutos, url, MORADO, url);
            return marco("Restablece tu contraseña", "Tu enlace para crear una contraseña nueva vence en " + minutos + " minutos.", cuerpo);
        }

        static String avisoCambio(String nombre) {
            String cuerpo = """
                    <p style="margin:0 0 16px">Hola <strong>%s</strong>,</p>
                    <p style="margin:0 0 16px">La contraseña de tu cuenta se cambió correctamente. Por seguridad, cerramos todas tus sesiones abiertas.</p>
                    <p style="margin:0;font-size:14px">Si <strong>no fuiste tú</strong>, solicita de inmediato una nueva recuperación de contraseña desde la pantalla de inicio de sesión.</p>
                    """.formatted(HtmlUtils.htmlEscape(nombre));
            return marco("Tu contraseña fue cambiada", "La contraseña de tu cuenta se cambió correctamente.", cuerpo);
        }

        static String avisoCambioCorreo(String nombre, String correoNuevoEnmascarado) {
            String cuerpo = """
                    <p style="margin:0 0 16px">Hola <strong>%s</strong>,</p>
                    <p style="margin:0 0 16px">El correo de tu cuenta se cambió a <strong>%s</strong>. Desde ahora los avisos y la recuperación de contraseña llegarán a esa dirección.</p>
                    <p style="margin:0;font-size:14px">Si <strong>no fuiste tú</strong>, escríbenos de inmediato para recuperar tu cuenta.</p>
                    """.formatted(HtmlUtils.htmlEscape(nombre), HtmlUtils.htmlEscape(correoNuevoEnmascarado));
            return marco("El correo de tu cuenta fue cambiado", "El correo de tu cuenta se cambió.", cuerpo);
        }

        private static String marco(String titulo, String preencabezado, String cuerpo) {
            return """
                    <!DOCTYPE html>
                    <html lang="es"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>%s</title></head>
                    <body style="margin:0;padding:0;background:%s">
                      <div style="display:none;max-height:0;overflow:hidden;opacity:0">%s</div>
                      <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background:%s;padding:32px 12px">
                        <tr><td align="center">
                          <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:520px">
                            <tr><td style="background:%s;background-image:linear-gradient(180deg,#FFD556,#E9BC45 55%%,#D4A53A);border-radius:28px;padding:36px 32px;font-family:Arial,Helvetica,sans-serif;font-size:16px;line-height:1.55;color:%s">
                              <img src="cid:%s" width="120" height="119" alt="Tipografía Típica de Santander" style="display:block;margin:0 auto 16px;border:0;width:120px;height:auto">
                              <h1 style="margin:0 0 20px;font-size:22px;text-align:center;color:%s">%s</h1>
                              %s
                            </td></tr>
                            <tr><td align="center" style="padding:20px 8px 0;font-family:Arial,Helvetica,sans-serif;font-size:12px;color:#bfb2cc">
                              Recibes este correo porque se solicitó una acción en tu cuenta.<br>Por favor no respondas a este mensaje.
                            </td></tr>
                          </table>
                        </td></tr>
                      </table>
                    </body></html>
                    """.formatted(HtmlUtils.htmlEscape(titulo), MORADO, HtmlUtils.htmlEscape(preencabezado), MORADO,
                    DORADO, TEXTO, LOGO_CID, TEXTO, HtmlUtils.htmlEscape(titulo), cuerpo);
        }
    }
}
