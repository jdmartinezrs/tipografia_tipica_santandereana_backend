package com.miproyecto.backend.tipografia.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.miproyecto.backend.config.SupabaseProperties;
import com.miproyecto.backend.storage.FontStorage;
import com.miproyecto.backend.tipografia.dto.FontUploadResult;
import com.miproyecto.backend.tipografia.model.Estilo;
import com.miproyecto.backend.tipografia.model.FontFile;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

class FontUploadServiceTest {
    FontUploadPersistenceService persistence = mock(FontUploadPersistenceService.class);
    FontStorage storage = mock(FontStorage.class);
    SupabaseProperties properties = new SupabaseProperties();
    ObjectMapper mapper = mock(ObjectMapper.class);
    WoffConverter converter = mock(WoffConverter.class);
    FontUploadService service;

    @BeforeEach void setup() {
        properties.setBucketPrivate("fuentes-tipograficas");
        properties.setBucketPreview("fuentes-previews");
        when(persistence.slug(1L)).thenReturn("roboto");
        service = new FontUploadService(persistence, storage, properties, mapper, converter);
    }

    @Test void uploadsValidFontAndRejectsInvalidBesideIt() {
        when(persistence.persist(anyLong(), anyString(), any(), any(), anyString(), anyString(), any(), any(), any(), any()))
                .thenReturn(new FontUploadPersistenceService.PersistedFile(FontUploadResult.Estado.CREADO));
        var good = new MockMultipartFile("files", "Roboto-Regular.woff2", "application/octet-stream", new byte[] {'w','O','F','2'});
        var bad = new MockMultipartFile("files", "Roboto-Bold.ttf", "font/ttf", new byte[] {1,2,3});

        List<FontUploadResult> results = service.upload(1L, List.of(good, bad), BigDecimal.TEN, null);

        assertEquals(FontUploadResult.Estado.CREADO, results.get(0).estado());
        assertEquals(FontFile.Formato.WOFF2, results.get(0).formato());
        assertEquals(FontUploadResult.Estado.RECHAZADO, results.get(1).estado());
        verify(storage).save("fuentes-tipograficas", "fonts/roboto/regular-normal.woff2", new byte[] {'w','O','F','2'}, "font/woff2");
        verify(storage).save("fuentes-previews", "previews/roboto/regular-normal.woff2", new byte[] {'w','O','F','2'}, "font/woff2");
        verify(persistence, times(1)).persist(anyLong(), anyString(), any(), any(), anyString(), anyString(), any(), any(), any(), any());
    }

    // RF-15 · 0.004 se guardaría como 0.00
    @Test void rejectsPricesThatDoNotFitInTwoDecimals() {
        var file = font("Roboto-Regular.ttf", ttf());
        var service = new FontUploadService(persistence, storage, properties, new ObjectMapper(), converter);
        for (String price : List.of("0", "-1", "0.004", "19.999", "10000000000"))
            assertEquals(400, assertThrows(ResponseStatusException.class,
                    () -> service.upload(1L, List.of(file), new BigDecimal(price), null)).getStatusCode().value(), price);
        for (String price : List.of("0", "-1", "0.004", "19.999", "\"5\""))
            assertEquals(400, assertThrows(ResponseStatusException.class, () -> service.upload(1L, List.of(file), BigDecimal.TEN,
                    "{\"Roboto-Regular.ttf\":" + price + "}")).getStatusCode().value(), price);
        verifyNoInteractions(storage);

        when(persistence.persist(anyLong(), anyString(), any(), any(), anyString(), anyString(), any(), any(), any(), any()))
                .thenReturn(new FontUploadPersistenceService.PersistedFile(FontUploadResult.Estado.CREADO));
        for (String price : List.of("0.01", "19.90", "20.000", "9999999999.99"))
            assertEquals(FontUploadResult.Estado.CREADO, service.upload(1L, List.of(file), new BigDecimal(price),
                    "{\"Roboto-Regular.ttf\":12.5}").get(0).estado(), price);
    }

    // Fuentes gratuitas RN-4
    @Test void aFreeFontIgnoresPrices() {
        when(persistence.esGratuita(1L)).thenReturn(true);
        when(persistence.persist(anyLong(), anyString(), any(), any(), anyString(), anyString(), any(), any(), any(), any()))
                .thenReturn(new FontUploadPersistenceService.PersistedFile(FontUploadResult.Estado.CREADO));
        for (BigDecimal price : new BigDecimal[] {null, BigDecimal.TEN})
            assertEquals(FontUploadResult.Estado.CREADO, service.upload(1L, List.of(font("Roboto-Regular.ttf", ttf())), price,
                    "{\"Roboto-Regular.ttf\":5}").get(0).estado());
        verify(persistence, times(2)).persist(anyLong(), anyString(), any(), any(), anyString(), anyString(), any(), isNull(), isNull(), any());
    }

    @Test void compensatesStorageWhenDatabaseFails() {
        when(persistence.persist(anyLong(), anyString(), any(), any(), anyString(), anyString(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("database unavailable"));
        var font = new MockMultipartFile("files", "Roboto-Regular.woff", "text/plain", new byte[] {'w','O','F','F'});
        var result = service.upload(1L, List.of(font), BigDecimal.TEN, null).get(0);
        assertEquals(FontUploadResult.Estado.RECHAZADO, result.estado());
        verify(storage).delete("fuentes-tipograficas", "fonts/roboto/regular-normal.woff");
    }

    @Test void convertsTtfAndStoresPreviewWithoutCreatingAnotherFontFile() {
        byte[] original = ttf();
        byte[] preview = new byte[] {'w','O','F','2', 1};
        when(converter.toPreviewWoff2(original, "TTF")).thenReturn(preview);
        when(storage.publicUrl("fuentes-previews", "previews/roboto/regular-normal.woff2"))
                .thenReturn("https://public/preview.woff2");
        when(persistence.persist(anyLong(), anyString(), any(), any(), anyString(), anyString(), any(), any(), any(), any()))
                .thenReturn(new FontUploadPersistenceService.PersistedFile(FontUploadResult.Estado.CREADO));

        var result = service.upload(1L, List.of(font("Roboto-Regular.ttf", original)), BigDecimal.TEN, null).get(0);

        assertEquals(FontUploadResult.Estado.CREADO, result.estado());
        assertNull(result.aviso());
        assertTrue(result.tienePreview());
        verify(storage).save("fuentes-tipograficas", "fonts/roboto/regular-normal.ttf", original, "font/ttf");
        verify(storage).save("fuentes-previews", "previews/roboto/regular-normal.woff2", preview, "font/woff2");
        verify(persistence).persist(anyLong(), anyString(), eq(Estilo.NORMAL), eq(FontFile.Formato.TTF),
                anyString(), anyString(), any(), any(), any(), eq("https://public/preview.woff2"));
    }

    @Test void conversionFailureKeepsOriginalAndReturnsWarning() {
        byte[] original = ttf();
        when(converter.toPreviewWoff2(original, "TTF")).thenThrow(new IllegalStateException("fontTools no disponible"));
        when(persistence.persist(anyLong(), anyString(), any(), any(), anyString(), anyString(), any(), any(), any(), any()))
                .thenReturn(new FontUploadPersistenceService.PersistedFile(FontUploadResult.Estado.CREADO));

        var result = service.upload(1L, List.of(font("Roboto-Regular.ttf", original)), BigDecimal.TEN, null).get(0);

        assertEquals(FontUploadResult.Estado.CREADO, result.estado());
        assertEquals("Archivo guardado sin vista previa: fontTools no disponible", result.aviso());
        assertFalse(result.tienePreview());
        verify(storage).save("fuentes-tipograficas", "fonts/roboto/regular-normal.ttf", original, "font/ttf");
        verify(storage, never()).save(eq("fuentes-previews"), anyString(), any(), anyString());
        verify(persistence).persist(anyLong(), anyString(), any(), any(), anyString(), anyString(), any(), any(), any(), isNull());
    }

    @Test void databaseFailureCompensatesOriginalAndPreview() {
        byte[] original = ttf();
        when(converter.toPreviewWoff2(original, "TTF")).thenReturn(new byte[] {'w','O','F','2'});
        when(storage.publicUrl(anyString(), anyString())).thenReturn("https://public/preview.woff2");
        when(persistence.persist(anyLong(), anyString(), any(), any(), anyString(), anyString(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("database unavailable"));

        var result = service.upload(1L, List.of(font("Roboto-Regular.ttf", original)), BigDecimal.TEN, null).get(0);

        assertEquals(FontUploadResult.Estado.RECHAZADO, result.estado());
        verify(storage).delete("fuentes-tipograficas", "fonts/roboto/regular-normal.ttf");
        verify(storage).delete("fuentes-previews", "previews/roboto/regular-normal.woff2");
    }

    @Test void reuploadIsIdempotentAndReplacesPreview() {
        byte[] original = ttf();
        byte[] preview = new byte[] {'w','O','F','2'};
        when(converter.toPreviewWoff2(original, "TTF")).thenReturn(preview);
        when(storage.publicUrl(anyString(), anyString())).thenReturn("https://public/preview.woff2");
        when(persistence.fileAlreadyExists(1L, "Regular", Estilo.NORMAL, FontFile.Formato.TTF)).thenReturn(true);
        when(persistence.persist(anyLong(), anyString(), any(), any(), anyString(), anyString(), any(), any(), any(), any()))
                .thenReturn(new FontUploadPersistenceService.PersistedFile(FontUploadResult.Estado.ACTUALIZADO));

        var first = service.upload(1L, List.of(font("Roboto-Regular.ttf", original)), BigDecimal.TEN, null).get(0);
        var second = service.upload(1L, List.of(font("Roboto-Regular.ttf", original)), BigDecimal.TEN, null).get(0);

        assertEquals(FontUploadResult.Estado.ACTUALIZADO, first.estado());
        assertEquals(FontUploadResult.Estado.ACTUALIZADO, second.estado());
        verify(storage, times(2)).save("fuentes-previews", "previews/roboto/regular-normal.woff2", preview, "font/woff2");
        verify(persistence, times(2)).persist(anyLong(), anyString(), any(), any(), anyString(), anyString(), any(), any(), any(), any());
    }

    @Test void directWoff2DoesNotUseConverter() {
        byte[] data = new byte[] {'w','O','F','2'};
        when(storage.publicUrl("fuentes-previews", "previews/roboto/regular-normal.woff2"))
                .thenReturn("https://public/preview.woff2");
        when(persistence.persist(anyLong(), anyString(), any(), any(), anyString(), anyString(), any(), any(), any(), any()))
                .thenReturn(new FontUploadPersistenceService.PersistedFile(FontUploadResult.Estado.CREADO));

        var result = service.upload(1L, List.of(font("Roboto-Regular.woff2", data)), BigDecimal.TEN, null).get(0);

        assertTrue(result.tienePreview());
        verifyNoInteractions(converter);
        verify(storage).save("fuentes-previews", "previews/roboto/regular-normal.woff2", data, "font/woff2");
    }

    @Test void databaseFailureCleansNewPreviewButPreservesExistingOriginal() {
        byte[] data = new byte[] {'w','O','F','2'};
        when(persistence.fileAlreadyExists(1L, "Regular", Estilo.NORMAL, FontFile.Formato.WOFF2)).thenReturn(true);
        when(storage.publicUrl(anyString(), anyString())).thenReturn("https://public/preview.woff2");
        when(persistence.persist(anyLong(), anyString(), any(), any(), anyString(), anyString(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("database unavailable"));

        var result = service.upload(1L, List.of(font("Roboto-Regular.woff2", data)), BigDecimal.TEN, null).get(0);

        assertEquals(FontUploadResult.Estado.RECHAZADO, result.estado());
        verify(storage, never()).delete("fuentes-tipograficas", "fonts/roboto/regular-normal.woff2");
        verify(storage).delete("fuentes-previews", "previews/roboto/regular-normal.woff2");
    }

    private MockMultipartFile font(String name, byte[] data) {
        return new MockMultipartFile("files", name, "application/octet-stream", data);
    }

    private byte[] ttf() {
        return new byte[] {0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
    }
}
