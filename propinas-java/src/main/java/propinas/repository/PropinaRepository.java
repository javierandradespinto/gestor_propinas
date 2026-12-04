package ar.javier.propinas.repository;

import ar.javier.propinas.model.Propina;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

/** Contrato: el servicio conoce estas operaciones, no el SQL concreto. */
public interface PropinaRepository {
    Optional<Propina> buscar(LocalDate fecha) throws SQLException;
    List<Propina> listar(YearMonth mes) throws SQLException;
    boolean insertar(LocalDate fecha, long centavos) throws SQLException;
    boolean corregir(LocalDate fecha, long centavos, long versionEsperada) throws SQLException;
}
