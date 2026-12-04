package ar.javier.propinas;

import ar.javier.propinas.config.PropinasConfiguration.LocalAppToken;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import static org.junit.jupiter.api.Assertions.*;

/** Verifica el servidor real: en particular, que ningún filtro consuma el PUT. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ServerSmokeTest {
    private static final Path DB = temporal();
    @LocalServerPort int port;
    @Autowired LocalAppToken token;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(5)).build();

    private static Path temporal() {
        try { return Files.createTempDirectory("propinas-server-").resolve("test.db"); }
        catch (java.io.IOException e) { throw new ExceptionInInitializerError(e); }
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registry) {
        registry.add("propinas.archivo", DB::toString);
    }

    @AfterAll
    static void limpiar() throws java.io.IOException {
        try (var paths = Files.walk(DB.getParent())) {
            for (Path p : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        }
    }

    private HttpResponse<String> escribir(String method, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/propinas"))
                .timeout(java.time.Duration.ofSeconds(10))
                .header("X-App-Token", token.value())
                .header("Content-Type", "application/x-www-form-urlencoded")
                .method(method, HttpRequest.BodyPublishers.ofString(body)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void funcionaConHttpRealYConservaElCuerpoDePut() throws Exception {
        var home = client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/")).timeout(java.time.Duration.ofSeconds(10)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, home.statusCode());
        assertTrue(home.body().contains(token.value()));
        assertEquals(201, escribir("POST", "fecha=2024-02-01&monto=0").statusCode());
        assertEquals(200, escribir("PUT", "fecha=2024-02-01&monto=8500%2C50&version=1").statusCode());
        var conflicto = escribir("PUT", "fecha=2024-02-01&monto=1&version=1");
        assertEquals(409, conflicto.statusCode());
        assertTrue(conflicto.body().contains("\"centavos\":850050"));
        assertTrue(conflicto.body().contains("\"version\":2"));
        assertEquals(413, escribir("PUT", "x=" + "a".repeat(4095)).statusCode());
    }
}
