package com.miproyecto.backend.notificacion;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

class SmtpEmailServiceTest {
    @Test void elCorreoLlevaElLogoIncrustadoYTextoPlano() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenAnswer(i -> new JavaMailSenderImpl().createMimeMessage());
        new SmtpEmailService(sender, "no-reply@test.local", 10)
                .enviarEnlaceRecuperacion("ana@correo.com", "Ana", "http://localhost:4200/auth/restablecer-password?token=abc");

        ArgumentCaptor<MimeMessage> enviado = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(enviado.capture());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        enviado.getValue().writeTo(out);
        String raw = out.toString();
        assertTrue(raw.contains("Content-ID: <logo>"), "falta el logo incrustado");
        assertTrue(raw.contains("image/png"));
        assertTrue(raw.contains("text/plain"));
        assertTrue(raw.contains("text/html"));
    }
}
