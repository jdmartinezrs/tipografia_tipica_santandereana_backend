package com.miproyecto.backend.usuario.foto;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * RF-05 · Valida una foto por su contenido y la re-codifica a un cuadrado de {@value #LADO} px.
 * Re-codificar descarta los metadatos (EXIF, GPS) y cualquier contenido extra del archivo original.
 */
public final class ImagenPerfil {
    public static final int LADO = 256;
    public static final int MAX_BYTES = 2 * 1024 * 1024;
    static final int MAX_PX = 6000;
    public static final String MENSAJE_VACIA = "Selecciona una imagen.";
    public static final String MENSAJE_GRANDE = "La imagen no puede superar 2 MB.";
    public static final String MENSAJE_FORMATO = "La imagen debe ser JPEG o PNG.";
    public static final String MENSAJE_DIMENSIONES = "La imagen es demasiado grande.";

    public record Resultado(byte[] bytes, String contentType, String extension) {}

    private ImagenPerfil() {}

    public static Resultado procesar(byte[] original) { return procesar(original, LADO); }

    /** RF-10 · Igual, con otro tamaño de salida. */
    public static Resultado procesar(byte[] original, int lado) {
        if (original == null || original.length == 0) throw invalida(MENSAJE_VACIA);
        if (original.length > MAX_BYTES) throw invalida(MENSAJE_GRANDE);
        String formato = formato(original);
        if (formato == null) throw invalida(MENSAJE_FORMATO);
        BufferedImage imagen = leer(original, formato);
        boolean alfa = imagen.getColorModel().hasAlpha();
        BufferedImage cuadrada = recortarYEscalar(imagen, alfa, lado);
        try {
            return alfa ? new Resultado(png(cuadrada), "image/png", "png") : new Resultado(jpeg(cuadrada), "image/jpeg", "jpg");
        } catch (IOException e) {
            throw invalida(MENSAJE_FORMATO);
        }
    }

    /** Firma de los primeros bytes: JPEG (FF D8 FF) o PNG (89 50 4E 47 0D 0A 1A 0A). */
    static String formato(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return "jpeg";
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        if (b.length < png.length) return null;
        for (int i = 0; i < png.length; i++) if (b[i] != png[i]) return null;
        return "png";
    }

    private static BufferedImage leer(byte[] data, String formato) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName(formato);
            if (in == null || !readers.hasNext()) throw invalida(MENSAJE_FORMATO);
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                // Se miran las dimensiones antes de decodificar para no reservar memoria de más.
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w <= 0 || h <= 0) throw invalida(MENSAJE_FORMATO);
                if (w > MAX_PX || h > MAX_PX) throw invalida(MENSAJE_DIMENSIONES);
                BufferedImage img = reader.read(0);
                if (img == null) throw invalida(MENSAJE_FORMATO);
                return img;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ResponseStatusException r) throw r;
            throw invalida(MENSAJE_FORMATO);
        }
    }

    private static BufferedImage recortarYEscalar(BufferedImage src, boolean alfa, int destino) {
        int lado = Math.min(src.getWidth(), src.getHeight());
        int x = (src.getWidth() - lado) / 2, y = (src.getHeight() - lado) / 2;
        BufferedImage out = new BufferedImage(destino, destino, alfa ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(src, 0, 0, destino, destino, x, y, x + lado, y + lado, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    private static byte[] png(BufferedImage img) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(img, "png", out)) throw new IOException("Sin escritor PNG");
        return out.toByteArray();
    }

    private static byte[] jpeg(BufferedImage img) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.85f);
            writer.write(null, new IIOImage(img, null, null), param);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    private static ResponseStatusException invalida(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }
}
