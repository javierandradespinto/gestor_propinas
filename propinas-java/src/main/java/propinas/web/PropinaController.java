package ar.javier.propinas.web;

import ar.javier.propinas.service.PropinaService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Adaptador HTTP: Spring convierte los objetos de respuesta a JSON. */
@RestController
@RequestMapping("/api/propinas")
public class PropinaController {
    private final PropinaService service;

    public PropinaController(PropinaService service) {
        this.service = service;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public Resumen resumen(HttpServletRequest request) throws SQLException {
        Map<String, String> query = parametros(request.getQueryString());
        YearMonth mes;
        try {
            mes = YearMonth.parse(query.getOrDefault("mes", ""));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Elegí un mes válido (AAAA-MM).");
        }
        return new Resumen(service.resumen(mes).stream().map(d -> new DiaRespuesta(
                d.fecha().toString(), d.fecha().getDayOfWeek().getValue(), d.semana(),
                d.propina() == null ? null : d.propina().centavos(),
                d.propina() == null ? null : d.propina().version())).toList());
    }

    @PostMapping(consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> crear(HttpServletRequest request) throws IOException, SQLException {
        return guardar(cuerpo(request), false);
    }

    @PutMapping(consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> corregir(HttpServletRequest request) throws IOException, SQLException {
        return guardar(cuerpo(request), true);
    }

    private ResponseEntity<?> guardar(Map<String, String> datos, boolean correccion) throws SQLException {
        Long version = null;
        if (correccion) {
            try {
                version = Long.valueOf(datos.getOrDefault("version", ""));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("La corrección requiere la versión anterior.");
            }
        }
        var resultado = service.guardar(datos.get("fecha"), datos.get("monto"), version);
        if (resultado.guardada()) {
            return ResponseEntity.status(correccion ? HttpStatus.OK : HttpStatus.CREATED)
                    .body(new Mensaje("Propina guardada."));
        }
        if (resultado.anterior().isPresent()) {
            var anterior = resultado.anterior().get();
            return ResponseEntity.status(HttpStatus.CONFLICT).body(new Conflicto(
                    "Ya hay una propina para esa fecha. Revisá el monto antes de corregir.",
                    anterior.centavos(), anterior.version()));
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new Mensaje("El registro a corregir ya no existe."));
    }

    private static Map<String, String> cuerpo(HttpServletRequest request) throws IOException {
        // Leer acotadamente evita cargar cuerpos arbitrariamente grandes en memoria.
        byte[] body = request.getInputStream().readNBytes(4097);
        if (body.length > 4096) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Solicitud demasiado grande.");
        }
        return parametros(new String(body, StandardCharsets.UTF_8));
    }

    private static Map<String, String> parametros(String texto) {
        Map<String, String> resultado = new HashMap<>();
        if (texto == null || texto.isBlank()) return resultado;
        for (String par : texto.split("&")) {
            String[] partes = par.split("=", 2);
            String clave = URLDecoder.decode(partes[0], StandardCharsets.UTF_8);
            String valor = URLDecoder.decode(partes.length == 2 ? partes[1] : "", StandardCharsets.UTF_8);
            if (resultado.putIfAbsent(clave, valor) != null) {
                throw new IllegalArgumentException("Campo repetido.");
            }
        }
        return resultado;
    }

    public record Mensaje(String mensaje) {}
    public record Conflicto(String mensaje, long centavos, long version) {}
    public record DiaRespuesta(String fecha, int dia, int semana, Long centavos, Long version) {}
    public record Resumen(List<DiaRespuesta> dias) {}
}
