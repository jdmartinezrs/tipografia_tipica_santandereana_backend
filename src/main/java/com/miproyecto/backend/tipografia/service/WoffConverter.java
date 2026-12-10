package com.miproyecto.backend.tipografia.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class WoffConverter {
    private static final Logger LOGGER = LoggerFactory.getLogger(WoffConverter.class);
    private static final Duration CONVERSION_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration STARTUP_CHECK_TIMEOUT = Duration.ofSeconds(10);
    private static final byte[] WOFF2_SIGNATURE = {'w', 'O', 'F', '2'};

    private final PythonExecutableResolver.Resolution python;

    @Autowired
    public WoffConverter(Environment environment) {
        this.python = PythonExecutableResolver.resolve(environment);
    }

    WoffConverter(PythonExecutableResolver.Resolution python) {
        this.python = python;
    }

    public byte[] toPreviewWoff2(byte[] fontBytes, String formatoOrigen) {
        if (fontBytes == null) {
            throw new FontConversionException("No se puede convertir una fuente nula.");
        }

        String extension = sourceExtension(formatoOrigen);
        Path inputFile = null;
        Path outputFile = null;
        try {
            inputFile = Files.createTempFile("font-preview-", extension);
            outputFile = Files.createTempFile("font-preview-", ".woff2");
            Files.write(inputFile, fontBytes);

            List<String> command = List.of(
                    python.executable(),
                    "-m", "fontTools.subset",
                    inputFile.toString(),
                    "--unicodes=U+0020-007E,U+00A0-00FF",
                    "--layout-features=*",
                    "--flavor=woff2",
                    "--output-file=" + outputFile);

            ProcessResult process;
            try {
                process = runAndDiscardOutput(command, CONVERSION_TIMEOUT);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new FontConversionException("Se interrumpió la conversión de la fuente.", e);
            }

            if (process.timedOut()) {
                throw new FontConversionException("La conversión de la fuente excedió el límite de 30 segundos.");
            }
            if (process.exitCode() != 0) {
                throw new FontConversionException(
                        "fontTools no pudo convertir la fuente (código de salida " + process.exitCode() + ").");
            }

            byte[] result = Files.readAllBytes(outputFile);
            if (!hasWoff2Signature(result)) {
                throw new FontConversionException("El resultado de la conversión no es un archivo WOFF2 válido.");
            }
            return result;
        } catch (IOException e) {
            throw new FontConversionException(
                    "No se pudo ejecutar Python o leer/escribir los archivos temporales de la conversión.", e);
        } finally {
            deleteQuietly(inputFile);
            deleteQuietly(outputFile);
        }
    }

    public PythonExecutableResolver.Resolution pythonResolution() {
        return python;
    }

    public Availability checkFontTools(Duration timeout) {
        try {
            ProcessResult result = runAndDiscardOutput(
                    List.of(python.executable(), "-m", "fontTools.subset", "--help"), timeout);
            if (result.timedOut()) {
                return new Availability(false,
                        "la comprobación excedió el límite de " + timeout.toSeconds() + " segundos");
            }
            if (result.exitCode() != 0) {
                return new Availability(false, "el intérprete terminó con código " + result.exitCode());
            }
            return new Availability(true, "disponible");
        } catch (IOException e) {
            return new Availability(false, "no se pudo iniciar el intérprete configurado");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Availability(false, "la comprobación fue interrumpida");
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void diagnosePythonOnStartup() {
        Availability availability = checkFontTools(STARTUP_CHECK_TIMEOUT);
        if (!availability.available()) {
            LOGGER.warn("Python/fontTools no disponible: las subidas se guardarán sin vista previa ({})",
                    availability.reason());
        }
    }

    private static ProcessResult runAndDiscardOutput(List<String> command, Duration timeout)
            throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        Thread outputDrainer = drainOutput(process);
        boolean completed;
        try {
            completed = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!completed) {
                process.destroyForcibly();
                process.waitFor();
            }
            outputDrainer.join();
        } catch (InterruptedException e) {
            process.destroyForcibly();
            throw e;
        }
        return new ProcessResult(completed ? process.exitValue() : -1, !completed);
    }

    private static String sourceExtension(String format) {
        if (format == null) {
            throw new FontConversionException("El formato de origen debe ser TTF u OTF.");
        }
        return switch (format.toUpperCase(Locale.ROOT)) {
            case "TTF" -> ".ttf";
            case "OTF" -> ".otf";
            default -> throw new FontConversionException("Formato de origen no soportado; use TTF u OTF.");
        };
    }

    private static Thread drainOutput(Process process) {
        Thread drainer = new Thread(() -> {
            try (InputStream stream = process.getInputStream()) {
                stream.transferTo(OutputStream.nullOutputStream());
            } catch (IOException ignored) {
                // Process output is intentionally discarded and never logged.
            }
        }, "font-converter-output-drainer");
        drainer.setDaemon(true);
        drainer.start();
        return drainer;
    }

    private static boolean hasWoff2Signature(byte[] bytes) {
        if (bytes.length < WOFF2_SIGNATURE.length) {
            return false;
        }
        for (int i = 0; i < WOFF2_SIGNATURE.length; i++) {
            if (bytes[i] != WOFF2_SIGNATURE[i]) {
                return false;
            }
        }
        return true;
    }

    private static void deleteQuietly(Path path) {
        if (path != null) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException ignored) {
                // Cleanup must not replace the original conversion result or failure.
            }
        }
    }

    public record Availability(boolean available, String reason) {
    }

    private record ProcessResult(int exitCode, boolean timedOut) {
    }
}
