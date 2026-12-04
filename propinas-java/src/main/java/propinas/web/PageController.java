package ar.javier.propinas.web;

import ar.javier.propinas.config.PropinasConfiguration.LocalAppToken;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** El HTML necesita el token de esta ejecución; CSS y JS los sirve Spring. */
@RestController
public class PageController {
    private final LocalAppToken token;

    public PageController(LocalAppToken token) {
        this.token = token;
    }

    @GetMapping(value = {"/", "/index.html"}, produces = MediaType.TEXT_HTML_VALUE)
    public String index() throws IOException {
        try (var in = new ClassPathResource("web/index.html").getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("__TOKEN__", token.value());
        }
    }
}
