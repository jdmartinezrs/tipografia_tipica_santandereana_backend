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
import tools.jackson.databind.ObjectMapper;

class FontUploadServiceTest {
    FontUploadPersistenceService persistence = mock(FontUploadPersistenceService.class);
    FontStorage storage = mock(FontStorage.class);
    SupabaseProperties properties = new SupabaseProperties();
    ObjectMapper mapper = mock(ObjectMapper.class);
    FontUploadService service;

    @BeforeEach void setup() {
        properties.setBucketPrivate("fuentes-tipograficas");
        properties.setBucketPreview("fuentes-previews");
        when(persistence.slug(1L)).thenReturn("roboto");
        service = new FontUploadService(persistence, storage, properties, mapper);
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

    @Test void compensatesStorageWhenDatabaseFails() {
        when(persistence.persist(anyLong(), anyString(), any(), any(), anyString(), anyString(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("database unavailable"));
        var font = new MockMultipartFile("files", "Roboto-Regular.woff", "text/plain", new byte[] {'w','O','F','F'});
        var result = service.upload(1L, List.of(font), BigDecimal.TEN, null).get(0);
        assertEquals(FontUploadResult.Estado.RECHAZADO, result.estado());
        verify(storage).delete("fuentes-tipograficas", "fonts/roboto/regular-normal.woff");
    }
}
