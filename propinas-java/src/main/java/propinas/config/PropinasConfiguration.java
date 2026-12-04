package ar.javier.propinas.config;

import ar.javier.propinas.repository.PropinaRepository;
import ar.javier.propinas.repository.SQLitePropinaRepository;
import ar.javier.propinas.service.PropinaService;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Conserva las clases de negocio independientes de Spring. */
@Configuration(proxyBeanMethods = false)
public class PropinasConfiguration {
    @Bean
    public PropinaRepository propinaRepository(@Value("${propinas.archivo}") String archivo) throws Exception {
        return new SQLitePropinaRepository(Path.of(archivo));
    }

    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of("America/Argentina/Buenos_Aires"));
    }

    @Bean
    public PropinaService propinaService(PropinaRepository repository, Clock clock) {
        return new PropinaService(repository, clock);
    }

    @Bean
    public LocalAppToken localAppToken() {
        return new LocalAppToken(UUID.randomUUID().toString());
    }

    public record LocalAppToken(String value) {}
}
