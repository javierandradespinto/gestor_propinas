package ar.javier.propinas;

import ar.javier.propinas.config.PropinasConfiguration.LocalAppToken;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PropinaApiTest.RelojDePrueba.class)
class PropinaApiTest {
    private static final Path DB = baseTemporal();
    @Autowired MockMvc mvc;
    @Autowired LocalAppToken token;

    private static Path baseTemporal() {
        try { return Files.createTempDirectory("propinas-api-").resolve("test.db"); }
        catch (java.io.IOException e) { throw new ExceptionInInitializerError(e); }
    }

    @AfterAll
    static void limpiarBaseTemporal() throws java.io.IOException {
        // JDBC cierra cada conexión por operación; no hay un pool abierto.
        try (var paths = Files.walk(DB.getParent())) {
            for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registry) {
        registry.add("propinas.archivo", DB::toString);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RelojDePrueba {
        @Bean @Primary
        Clock relojFijo() {
            return Clock.fixed(Instant.parse("2026-11-30T18:00:00Z"),
                    ZoneId.of("America/Argentina/Buenos_Aires"));
        }
    }

    private MockHttpServletRequestBuilder local(MockHttpServletRequestBuilder request) {
        return request.header("Host", "127.0.0.1:8080").with(r -> { r.setLocalPort(8080); return r; });
    }

    private MockHttpServletRequestBuilder formulario(MockHttpServletRequestBuilder request, String body) {
        return local(request).header("X-App-Token", token.value())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).content(body);
    }

    @Test
    void consultaConservaCamposNulosYBloques() throws Exception {
        mvc.perform(local(get("/api/propinas?mes=2024-02")))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.dias", hasSize(25)))
                .andExpect(jsonPath("$.dias[0].fecha").value("2024-02-01"))
                .andExpect(jsonPath("$.dias[0].dia").value(4))
                .andExpect(jsonPath("$.dias[0].semana").value(1))
                .andExpect(jsonPath("$.dias[0].centavos").value(nullValue()))
                .andExpect(jsonPath("$.dias[0].version").value(nullValue()))
                .andExpect(jsonPath("$.dias[6].semana").value(2));
    }

    @Test
    void creaCorrigeYRechazaUnaVersionVieja() throws Exception {
        String body = "fecha=2026-10-01&monto=0";
        mvc.perform(formulario(post("/api/propinas"), body)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.mensaje").value("Propina guardada."));
        mvc.perform(formulario(post("/api/propinas"), body)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.centavos").value(0)).andExpect(jsonPath("$.version").value(1));
        mvc.perform(formulario(put("/api/propinas"), "fecha=2026-10-01&monto=8500%2C50&version=1"))
                .andExpect(status().isOk());
        mvc.perform(formulario(put("/api/propinas"), "fecha=2026-10-01&monto=1&version=1"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.centavos").value(850050))
                .andExpect(jsonPath("$.version").value(2));
        mvc.perform(local(get("/api/propinas?mes=2026-10"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.dias[0].centavos").value(850050))
                .andExpect(jsonPath("$.dias[0].version").value(2));
    }

    @ParameterizedTest
    @CsvSource({
        "fecha=2026-10-05&monto=100,400",
        "fecha=2026-12-01&monto=100,400",
        "fecha=2026-02-30&monto=100,400",
        "fecha=2026-10-02&monto=-1,400",
        "fecha=2026-10-02&monto=1.234,400",
        "fecha=2026-10-02&monto=1&monto=2,400",
        "fecha=2026-10-02&monto=%ZZ,400"
    })
    void validaFormularios(String body, int codigo) throws Exception {
        mvc.perform(formulario(post("/api/propinas"), body)).andExpect(status().is(codigo))
                .andExpect(jsonPath("$.mensaje", not(emptyOrNullString())));
    }

    @Test
    void distingueFaltaDeVersionRegistroAusenteYVersionInvalida() throws Exception {
        mvc.perform(formulario(put("/api/propinas"), "fecha=2026-10-03&monto=100"))
                .andExpect(status().isBadRequest());
        mvc.perform(formulario(put("/api/propinas"), "fecha=2026-10-03&monto=100&version=0"))
                .andExpect(status().isBadRequest());
        mvc.perform(formulario(put("/api/propinas"), "fecha=2026-10-03&monto=100&version=1"))
                .andExpect(status().isNotFound());
    }

    @Test
    void rechazaHostExternoYTokenIncorrecto() throws Exception {
        mvc.perform(get("/api/propinas?mes=2026-10").header("Host", "externo.example:8080"))
                .andExpect(status().isForbidden());
        mvc.perform(local(post("/api/propinas")).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .content("fecha=2026-10-02&monto=1")).andExpect(status().isForbidden());
        mvc.perform(local(put("/api/propinas")).header("X-App-Token", "viejo")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .content("fecha=2026-10-02&monto=1&version=1")).andExpect(status().isForbidden());
    }

    @Test
    void variantesDeRutaNoEvitanLaProteccionDeEscritura() throws Exception {
        for (String ruta : new String[]{"/api/propinas;x=1", "/api/propinas/", "//api/propinas"}) {
            mvc.perform(local(post(ruta)).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .content("fecha=2026-10-02&monto=1")).andExpect(status().isForbidden());
        }
    }

    @Test
    void aceptaLocalhostYConservaCabecerasDeProteccion() throws Exception {
        mvc.perform(get("/api/propinas?mes=2024-02").header("Host", "localhost:8080")
                        .with(r -> { r.setLocalPort(8080); return r; }))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")));
    }

    @Test
    void conservaErroresDeProtocoloYLimiteDeCuerpo() throws Exception {
        mvc.perform(local(get("/api/propinas?mes=invalido"))).andExpect(status().isBadRequest());
        mvc.perform(local(get("/api/propinas?mes=2026-10&mes=2026-11")))
                .andExpect(status().isBadRequest());
        mvc.perform(local(delete("/api/propinas"))).andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", allOf(containsString("GET"), containsString("POST"), containsString("PUT"))))
                .andExpect(jsonPath("$.mensaje").value("Método no permitido."));
        mvc.perform(local(post("/api/propinas")).header("X-App-Token", token.value())
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnsupportedMediaType()).andExpect(jsonPath("$.mensaje").exists());
        mvc.perform(formulario(post("/api/propinas"), "x=" + "a".repeat(4095)))
                .andExpect(status().isPayloadTooLarge()).andExpect(jsonPath("$.mensaje").exists());
        mvc.perform(formulario(put("/api/propinas"), "x=" + "a".repeat(4095)))
                .andExpect(status().isPayloadTooLarge());
        mvc.perform(local(get("/no-existe"))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje").value("Ruta inexistente."));
    }

    @Test
    void entregaHtmlConTokenYRecursosSinModificarLaPantalla() throws Exception {
        for (String ruta : new String[]{"/", "/index.html"}) {
            mvc.perform(local(get(ruta))).andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                    .andExpect(content().string(containsString(token.value())))
                    .andExpect(content().string(not(containsString("__TOKEN__"))));
        }
        mvc.perform(local(get("/app.js"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("cargarResumen")));
        mvc.perform(local(get("/style.css"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("oscuro")));
    }
}
