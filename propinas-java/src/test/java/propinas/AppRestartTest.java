package ar.javier.propinas;

import ar.javier.propinas.config.PropinasConfiguration.LocalAppToken;
import ar.javier.propinas.service.PropinaService;
import java.nio.file.Path;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import static org.junit.jupiter.api.Assertions.*;

class AppRestartTest {
    @TempDir Path dir;

    @Test
    void reiniciarSpringConservaDatosYRenuevaToken() {
        String archivo = "--propinas.archivo=" + dir.resolve("restart.db");
        String tokenAnterior;
        try (var app = new SpringApplicationBuilder(App.class).web(WebApplicationType.NONE).run(archivo)) {
            tokenAnterior = app.getBean(LocalAppToken.class).value();
            assertTrue(app.getBean(PropinaService.class).guardar("2024-02-01", "8500,50", null).guardada());
        } catch (Exception e) { throw new AssertionError(e); }
        try (var app = new SpringApplicationBuilder(App.class).web(WebApplicationType.NONE).run(archivo)) {
            var propina = app.getBean(PropinaService.class).resumen(YearMonth.of(2024, 2)).get(0).propina();
            assertEquals(850050, propina.centavos());
            assertEquals(1, propina.version());
            assertNotEquals(tokenAnterior, app.getBean(LocalAppToken.class).value());
        } catch (Exception e) { throw new AssertionError(e); }
    }
}
