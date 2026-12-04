package ar.javier.propinas.web;

import ar.javier.propinas.config.PropinasConfiguration.LocalAppToken;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Mantiene las protecciones de la aplicación personal local. No es un login. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LocalAccessFilter extends OncePerRequestFilter {
    private final LocalAppToken token;
    private final ObjectMapper mapper;

    public LocalAccessFilter(LocalAppToken token, ObjectMapper mapper) {
        this.token = token;
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Content-Security-Policy", "default-src 'self'; style-src 'self'; script-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'");
        String host = request.getHeader("Host");
        int port = request.getLocalPort();
        if (!("127.0.0.1:" + port).equals(host) && !("localhost:" + port).equals(host)) {
            rechazar(response, "Acceso local inválido.");
            return;
        }
        if ((request.getMethod().equals("POST") || request.getMethod().equals("PUT"))
                && !token.value().equals(request.getHeader("X-App-Token"))) {
            rechazar(response, "Recargá la página para guardar.");
            return;
        }
        chain.doFilter(request, response);
    }

    private void rechazar(HttpServletResponse response, String mensaje) throws IOException {
        response.setStatus(403);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        mapper.writeValue(response.getWriter(), new PropinaController.Mensaje(mensaje));
    }
}
