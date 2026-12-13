package com.miproyecto.backend.tipografia.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.miproyecto.backend.tipografia.service.FontUploadService;
import com.miproyecto.backend.tipografia.service.TipografiaAdminService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AdminTipografiaControllerTest {
    private final FontUploadService service = org.mockito.Mockito.mock(FontUploadService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AdminTipografiaController(service,
            org.mockito.Mockito.mock(TipografiaAdminService.class))).build();

    @Test
    void bindsTextFieldsAsFormParametersAndFilesAsParts() throws Exception {
        var file = new MockMultipartFile("files", "Roboto-Regular.woff2", "application/octet-stream",
                new byte[] {'w', 'O', 'F', '2'});
        when(service.upload(org.mockito.ArgumentMatchers.eq(7L), org.mockito.ArgumentMatchers.anyList(),
                org.mockito.ArgumentMatchers.eq(new BigDecimal("12.50")),
                org.mockito.ArgumentMatchers.eq("{\"Roboto-Regular.woff2\":12.50}"))).thenReturn(List.of());

        mvc.perform(multipart("/api/admin/tipografias/7/variantes")
                        .file(file)
                        .param("precio", "12.50")
                        .param("precios", "{\"Roboto-Regular.woff2\":12.50}"))
                .andExpect(status().isOk());

        verify(service).upload(org.mockito.ArgumentMatchers.eq(7L), org.mockito.ArgumentMatchers.anyList(),
                org.mockito.ArgumentMatchers.eq(new BigDecimal("12.50")),
                org.mockito.ArgumentMatchers.eq("{\"Roboto-Regular.woff2\":12.50}"));
    }
}
