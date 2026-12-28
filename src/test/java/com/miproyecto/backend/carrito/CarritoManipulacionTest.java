package com.miproyecto.backend.carrito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.miproyecto.backend.artista.model.Artista;
import com.miproyecto.backend.auth.repository.RefreshTokenRepository;
import com.miproyecto.backend.carrito.controller.CarritoController;
import com.miproyecto.backend.carrito.dto.CarritoItemRequest;
import com.miproyecto.backend.carrito.dto.CarritoLicenciaRequest;
import com.miproyecto.backend.carrito.model.CarritoItem;
import com.miproyecto.backend.carrito.repository.CarritoItemRepository;
import com.miproyecto.backend.carrito.service.CarritoService;
import com.miproyecto.backend.categoria.model.Categoria;
import com.miproyecto.backend.config.GlobalExceptionHandler;
import com.miproyecto.backend.config.PasswordConfig;
import com.miproyecto.backend.config.SecurityConfig;
import com.miproyecto.backend.licencia.model.Licencia;
import com.miproyecto.backend.licencia.repository.LicenciaRepository;
import com.miproyecto.backend.peso.model.Peso;
import com.miproyecto.backend.tipografia.model.*;
import com.miproyecto.backend.tipografia.repository.*;
import com.miproyecto.backend.tipografia.service.CatalogoService;
import com.miproyecto.backend.usuario.model.Usuario;
import com.miproyecto.backend.usuario.repository.UsuarioRepository;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * RF-15 · Auditoría: de la petición HTTP al total, con el servicio real y solo la base de datos simulada.
 * Londrina: pesos 30 y 25, familia 50. Comercial: +15.
 */
@WebMvcTest(controllers = CarritoController.class)
@Import({SecurityConfig.class, PasswordConfig.class, GlobalExceptionHandler.class, CarritoService.class, CatalogoService.class})
@TestPropertySource(properties = "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
class CarritoManipulacionTest {
    /** Todo lo que un cliente podría intentar imponer. */
    private static final String FALSOS = """
            ,"precio":1,"precioBase":-500,"precioLicencia":0,"precioExtra":-15,"subtotal":1,"total":1,"descuento":100,
            "ahorro":999,"moneda":"XXX","usuarioId":2,"itemId":7,"resumen":{"productos":0,"licencias":0,"total":0},
            "items":[{"id":100,"subtotal":0}],"licencias":[{"id":2,"precioExtra":0}],"licencia":{"licenciaId":2,"precioExtra":0}""";

    @Autowired MockMvc mvc;
    @MockitoBean UserDetailsService userDetailsService;
    @MockitoBean RefreshTokenRepository refreshTokenRepository;
    @MockitoBean com.miproyecto.backend.cupon.service.CuponService cupones;
    @MockitoBean CarritoItemRepository items;
    @MockitoBean UsuarioRepository usuarios;
    @MockitoBean TipografiaRepository tipografias;
    @MockitoBean VarianteRepository variantes;
    @MockitoBean FontFileRepository archivos;
    @MockitoBean LicenciaRepository licencias;
    private final List<CarritoItem> guardados = new ArrayList<>();
    private long secuencia = 100;

    @BeforeEach void setup() {
        Usuario ana = mock(Usuario.class);
        when(ana.getUsuarioId()).thenReturn(1L);
        when(usuarios.findForUpdateByUsername("ana")).thenReturn(Optional.of(ana));
        when(usuarios.findByUsernameIgnoreCase("ana")).thenReturn(Optional.of(ana));

        Categoria display = new Categoria("Display");
        display.setEstado(Categoria.Estado.ACTIVA);
        Tipografia londrina = mock(Tipografia.class);
        when(londrina.getTipografiaId()).thenReturn(1L);
        when(londrina.getNombre()).thenReturn("Londrina");
        when(londrina.getEstado()).thenReturn(Tipografia.Estado.PUBLICADA);
        when(londrina.getArtista()).thenReturn(new Artista("Roda Bole"));
        when(londrina.getCategoria()).thenReturn(display);
        when(londrina.getPrecioFamilia()).thenReturn(new BigDecimal("50"));
        when(tipografias.findById(1L)).thenReturn(Optional.of(londrina));
        when(tipografias.getReferenceById(1L)).thenReturn(londrina);

        List<Variante> pesos = List.of(variante(10, 300, "30"), variante(11, 400, "25"));
        when(variantes.findCatalogoDetailByTipografiaId(1L)).thenReturn(pesos);
        when(archivos.findAllByVariante_VarianteIdInAndEstado(any(), eq(FontFile.Estado.DISPONIBLE))).thenReturn(pesos.stream().map(v -> {
            FontFile f = new FontFile();
            f.setVariante(v);
            f.setFormato(FontFile.Formato.TTF);
            return f;
        }).toList());
        for (Variante v : pesos) when(variantes.getReferenceById(v.getVarianteId())).thenReturn(v);
        List<Licencia> activas = List.of(licencia(1, Licencia.Tipo.PERSONAL, "0"), licencia(2, Licencia.Tipo.COMERCIAL, "15"));
        for (Licencia l : activas) when(licencias.getReferenceById(l.getLicenciaId())).thenReturn(l);
        when(licencias.findAllByEstadoOrderByPrecioExtraAscLicenciaIdAsc(Licencia.Estado.ACTIVA)).thenReturn(activas);

        when(items.findAllByUsuario_UsuarioIdOrderByItemIdAsc(1L)).thenAnswer(x -> List.copyOf(guardados));
        when(items.findByItemIdAndUsuario_UsuarioId(anyLong(), eq(1L))).thenAnswer(x -> guardados.stream()
                .filter(i -> i.getItemId().equals(x.getArgument(0))).findFirst());
        when(items.save(any())).thenAnswer(x -> {
            CarritoItem i = x.getArgument(0);
            ReflectionTestUtils.setField(i, "itemId", secuencia++);
            guardados.add(i);
            return i;
        });
    }

    @Test void losImportesEnviadosAlAgregarNoCambianElTotal() throws Exception {
        esperarTotal(agregar("\"licenciaId\":2,\"varianteIds\":[10]" + FALSOS), 45);
        esperarTotal(enviar(get("/api/carrito?total=1&precio=0&descuento=100")), 45);
    }

    @Test void losImportesEnviadosEnLaFamiliaNoCambianElTotal() throws Exception {
        esperarTotal(agregar("\"licenciaId\":2,\"familia\":true" + FALSOS), 65);
    }

    @Test void losImportesEnviadosAlCambiarLaLicenciaNoCambianElTotal() throws Exception {
        agregar("\"licenciaId\":1,\"varianteIds\":[10]").andExpect(status().isOk());
        esperarTotal(enviar(patch("/api/carrito/items/100?precioExtra=0").contentType("application/json").content("{\"licenciaId\":2" + FALSOS + "}")), 45);
    }

    @Test void repetirPesosNoAlteraElCobro() throws Exception {
        esperarTotal(agregar("\"licenciaId\":2,\"varianteIds\":[10,10,10]"), 45);
    }

    @Test void rechazaCombinacionesParaPagarMenos() throws Exception {
        for (String cuerpo : List.of(
                "\"licenciaId\":2,\"varianteIds\":[999]",                    // peso de otra fuente
                "\"licenciaId\":-1,\"varianteIds\":[10]",                    // licencia inexistente
                "\"licenciaId\":{\"id\":2,\"precioExtra\":0},\"varianteIds\":[10]", // licencia con precio propio
                "\"licenciaId\":null,\"varianteIds\":[10]",
                "\"licenciaId\":2,\"varianteIds\":[]",
                "\"licenciaId\":2,\"varianteIds\":[null]",
                "\"licenciaId\":2,\"familia\":true,\"varianteIds\":[10]"))
            agregar(cuerpo).andExpect(status().isBadRequest());
        assertEquals(List.of(), guardados);
    }

    @Test void noHayRutaParaEscribirTotalesNiPrecios() throws Exception {
        for (var peticion : List.of(put("/api/carrito"), patch("/api/carrito"), post("/api/carrito")))
            enviar(peticion.contentType("application/json").content("{\"total\":1}")).andExpect(status().isMethodNotAllowed());
        for (var peticion : List.of(put("/api/tipografias/1"), post("/api/tipografias"), post("/api/admin/tipografias/1/variantes")))
            enviar(peticion.contentType("application/json").content("{\"precioFamilia\":1}")).andExpect(status().isForbidden());
    }

    /** Si alguien añade un importe a lo que recibe el carrito, esta prueba obliga a revisarlo. */
    @Test void lasPeticionesDelCarritoSoloLlevanIdentificadores() {
        assertEquals(List.of("tipografiaId", "licenciaId", "varianteIds", "familia", "licenciaId"),
                Stream.of(CarritoItemRequest.class, CarritoLicenciaRequest.class)
                        .flatMap(c -> Arrays.stream(c.getRecordComponents())).map(RecordComponent::getName).toList());
    }

    private ResultActions agregar(String campos) throws Exception {
        return enviar(post("/api/carrito/items").contentType("application/json").content("{\"tipografiaId\":1," + campos + "}"));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder peticion) throws Exception {
        return mvc.perform(peticion.with(jwt().jwt(j -> j.subject("ana")).authorities(List.of(new SimpleGrantedAuthority("ROLE_CLIENTE")))));
    }

    private static void esperarTotal(ResultActions respuesta, int total) throws Exception {
        respuesta.andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].subtotal").value(total)).andExpect(jsonPath("$.resumen.total").value(total));
    }

    private static Licencia licencia(long id, Licencia.Tipo tipo, String extra) {
        Licencia l = new Licencia();
        l.setLicenciaId(id); l.setTipo(tipo); l.setDescripcion("Uso " + tipo); l.setPrecioExtra(new BigDecimal(extra));
        return l;
    }

    private static Variante variante(long id, int grosor, String precio) {
        Peso peso = mock(Peso.class);
        when(peso.getGrosor()).thenReturn((short) grosor);
        when(peso.getNombre()).thenReturn("Peso " + grosor);
        Variante v = new Variante();
        v.setVarianteId(id); v.setPeso(peso); v.setPrecio(new BigDecimal(precio));
        return v;
    }
}
