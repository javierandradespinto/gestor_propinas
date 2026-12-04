package ar.javier.propinas.repository;

import ar.javier.propinas.model.Propina;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.*;
import java.util.*;

/** Implementación JDBC del repositorio. Abre y cierra una conexión por operación. */
public final class SQLitePropinaRepository implements PropinaRepository {
    private final String url;

    public SQLitePropinaRepository(Path archivo) throws Exception {
        Path absoluto = archivo.toAbsolutePath();
        Files.createDirectories(absoluto.getParent());
        Class.forName("org.sqlite.JDBC");
        url = "jdbc:sqlite:" + absoluto;
        try (Connection c = conectar(); Statement s = c.createStatement()) {
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS propina (
                    fecha TEXT PRIMARY KEY NOT NULL,
                    centavos INTEGER NOT NULL CHECK(centavos BETWEEN 0 AND 100000000000),
                    version INTEGER NOT NULL DEFAULT 1 CHECK(version > 0),
                    creada_en TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    modificada_en TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
        }
    }

    private Connection conectar() throws SQLException {
        Connection c = DriverManager.getConnection(url);
        try (Statement s = c.createStatement()) {
            s.execute("PRAGMA busy_timeout = 5000");
        } catch (SQLException e) { c.close(); throw e; }
        return c;
    }

    private Propina leer(ResultSet r) throws SQLException {
        return new Propina(LocalDate.parse(r.getString("fecha")),
                r.getLong("centavos"), r.getLong("version"));
    }

    @Override public Optional<Propina> buscar(LocalDate fecha) throws SQLException {
        try (Connection c = conectar(); PreparedStatement p = c.prepareStatement(
                "SELECT fecha, centavos, version FROM propina WHERE fecha = ?")) {
            p.setString(1, fecha.toString());
            try (ResultSet r = p.executeQuery()) {
                return r.next() ? Optional.of(leer(r)) : Optional.empty();
            }
        }
    }

    @Override public List<Propina> listar(YearMonth mes) throws SQLException {
        List<Propina> resultado = new ArrayList<>();
        try (Connection c = conectar(); PreparedStatement p = c.prepareStatement(
                "SELECT fecha, centavos, version FROM propina WHERE fecha >= ? AND fecha < ? ORDER BY fecha")) {
            p.setString(1, mes.atDay(1).toString());
            p.setString(2, mes.plusMonths(1).atDay(1).toString());
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) resultado.add(leer(r));
            }
        }
        return resultado;
    }

    @Override public boolean insertar(LocalDate fecha, long centavos) throws SQLException {
        // El conflicto se resuelve en la base: dos solicitudes simultáneas no duplican el día.
        try (Connection c = conectar(); PreparedStatement p = c.prepareStatement(
                "INSERT INTO propina(fecha, centavos) VALUES (?, ?) ON CONFLICT(fecha) DO NOTHING")) {
            p.setString(1, fecha.toString()); p.setLong(2, centavos);
            return p.executeUpdate() == 1;
        }
    }

    @Override public boolean corregir(LocalDate fecha, long centavos, long versionEsperada) throws SQLException {
        // Bloqueo optimista: solo actualiza la versión que el usuario vio y confirmó.
        try (Connection c = conectar(); PreparedStatement p = c.prepareStatement("""
                UPDATE propina SET centavos = ?, version = version + 1,
                    modificada_en = CURRENT_TIMESTAMP WHERE fecha = ? AND version = ?
                """)) {
            p.setLong(1, centavos); p.setString(2, fecha.toString()); p.setLong(3, versionEsperada);
            return p.executeUpdate() == 1;
        }
    }
}
