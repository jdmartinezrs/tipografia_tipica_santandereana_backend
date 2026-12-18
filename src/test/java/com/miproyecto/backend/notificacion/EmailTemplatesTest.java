package com.miproyecto.backend.notificacion;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class EmailTemplatesTest {
    @Test void recuperacionIncluyeEnlaceExpiracionYEscapaNombre() throws Exception {
        String html = SmtpEmailService.EmailTemplates.recuperacion("<Ana>", "http://localhost:4200/auth/restablecer-password?token=a-b_c", 10);
        assertTrue(html.contains("href=\"http://localhost:4200/auth/restablecer-password?token=a-b_c\""));
        assertTrue(html.contains("10 minutos"));
        assertTrue(html.contains("&lt;Ana&gt;"));
        assertFalse(html.contains("<Ana>"));
        // Vista previa para revisar el diseño en el navegador: target/email-preview/recuperacion.html
        // (en el navegador el logo CID se reemplaza por el archivo local)
        assertTrue(html.contains("src=\"cid:logo\""));
        assertNotNull(getClass().getClassLoader().getResource(SmtpEmailService.EmailTemplates.LOGO_RECURSO), "falta el logo en resources");
        Path dir = Path.of("target", "email-preview"); Files.createDirectories(dir);
        Files.copy(Path.of("src/main/resources", SmtpEmailService.EmailTemplates.LOGO_RECURSO), dir.resolve("logo.png"),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Files.writeString(dir.resolve("recuperacion.html"), html.replace("cid:logo", "logo.png"));
        Files.writeString(dir.resolve("aviso-cambio.html"),
                SmtpEmailService.EmailTemplates.avisoCambio("Ana").replace("cid:logo", "logo.png"));
    }

    @Test void avisoCambioEscapaNombre() {
        String html = SmtpEmailService.EmailTemplates.avisoCambio("<script>");
        assertTrue(html.contains("&lt;script&gt;"));
        assertFalse(html.contains("<script>"));
    }
}
