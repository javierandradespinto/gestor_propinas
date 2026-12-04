package ar.javier.propinas.web;

import java.sql.SQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Una única traducción de errores a {mensaje: ...}, sin exponer SQL al navegador. */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Object> entrada(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new PropinaController.Mensaje(e.getMessage()));
    }

    @ExceptionHandler(SQLException.class)
    public ResponseEntity<Object> base(SQLException e) {
        log.error("No se pudo operar con la base de datos", e);
        return ResponseEntity.internalServerError().body(new PropinaController.Mensaje(
                "No se pudo guardar o consultar. Volvé a intentar."));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> inesperado(Exception e) {
        log.error("Error interno", e);
        return ResponseEntity.internalServerError().body(new PropinaController.Mensaje("Ocurrió un error interno."));
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String mensaje = switch (status.value()) {
            case 400 -> "Solicitud inválida.";
            case 404 -> "Ruta inexistente.";
            case 405 -> "Método no permitido.";
            case 413 -> "Solicitud demasiado grande.";
            case 415 -> "Formato de solicitud inválido.";
            default -> "No se pudo procesar la solicitud.";
        };
        if (ex instanceof ResponseStatusException e && e.getReason() != null) mensaje = e.getReason();
        return super.handleExceptionInternal(ex, new PropinaController.Mensaje(mensaje), headers, status, request);
    }
}
