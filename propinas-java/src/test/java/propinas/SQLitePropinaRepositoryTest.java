package ar.javier.propinas;

import ar.javier.propinas.repository.SQLitePropinaRepository;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SQLitePropinaRepositoryTest {
    @TempDir Path dir;

    @Test
    void reabreUnaBaseConElEsquemaAnteriorSinPerderDatos() throws Exception {
        Path db = dir.resolve("existente.db");
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + db); var s = c.createStatement()) {
            s.executeUpdate("""
                CREATE TABLE propina (
                  fecha TEXT PRIMARY KEY NOT NULL,
                  centavos INTEGER NOT NULL CHECK(centavos BETWEEN 0 AND 100000000000),
                  version INTEGER NOT NULL DEFAULT 1 CHECK(version > 0),
                  creada_en TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  modificada_en TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)
                """);
            s.executeUpdate("INSERT INTO propina(fecha,centavos) VALUES ('2026-10-01',0)");
        }
        LocalDate fecha = LocalDate.of(2026, 10, 1);
        var repo = new SQLitePropinaRepository(db);
        assertEquals(0, repo.buscar(fecha).orElseThrow().centavos());
        assertFalse(repo.insertar(fecha, 999));
        assertTrue(repo.corregir(fecha, 850050, 1));
        assertFalse(repo.corregir(fecha, 999, 1));
        var reabierta = new SQLitePropinaRepository(db);
        var actual = reabierta.buscar(fecha).orElseThrow();
        assertEquals(850050, actual.centavos());
        assertEquals(2, actual.version());
        assertTrue(reabierta.listar(YearMonth.of(2026, 11)).isEmpty());
        assertFalse(reabierta.corregir(fecha.plusDays(1), 100, 1));
    }

    @Test
    void soloUnaInsercionYUnaCorreccionConcurrenteGanan() throws Exception {
        var repo = new SQLitePropinaRepository(dir.resolve("concurrente.db"));
        var fecha = LocalDate.of(2026, 10, 2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> repo.insertar(fecha, 100));
            var b = pool.submit(() -> repo.insertar(fecha, 200));
            assertNotEquals(a.get(), b.get());
            var c = pool.submit(() -> repo.corregir(fecha, 300, 1));
            var d = pool.submit(() -> repo.corregir(fecha, 400, 1));
            assertNotEquals(c.get(), d.get());
            assertEquals(2, repo.buscar(fecha).orElseThrow().version());
        } finally {
            pool.shutdownNow();
        }
    }
}
