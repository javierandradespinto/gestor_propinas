package ar.javier.propinas;

import ar.javier.propinas.model.Propina;
import ar.javier.propinas.repository.PropinaRepository;
import ar.javier.propinas.service.PropinaService;
import java.time.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PropinaServiceTest {
    private PropinaRepository repository;
    private PropinaService service;

    @BeforeEach
    void preparar() {
        repository = mock(PropinaRepository.class);
        service = new PropinaService(repository, Clock.fixed(Instant.parse("2026-11-30T18:00:00Z"),
                ZoneId.of("America/Argentina/Buenos_Aires")));
    }

    @ParameterizedTest
    @CsvSource({"'8500,50',850050", "8500.50,850050", "0,0", "1000000000,100000000000"})
    void convierteSinPerderCentavos(String texto, long esperado) {
        assertEquals(esperado, service.convertirCentavos(texto));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "-1", "8.500,50", "1.234", "1000000000.01", "NaN"})
    void rechazaMontosInvalidos(String texto) {
        assertThrows(IllegalArgumentException.class, () -> service.convertirCentavos(texto));
    }

    @Test
    void rechazaMontoNulo() {
        assertThrows(IllegalArgumentException.class, () -> service.convertirCentavos(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-10-05", "2026-12-01", "2026-02-30", "1999-12-31", ""})
    void rechazaFechasInvalidas(String texto) {
        assertThrows(IllegalArgumentException.class, () -> service.validarFecha(texto));
    }

    @Test
    void usaLaFechaArgentinaAlCambiarElDiaEnUtc() {
        var cercaDeMedianoche = new PropinaService(repository, Clock.fixed(
                Instant.parse("2026-10-04T01:00:00Z"), ZoneId.of("America/Argentina/Buenos_Aires")));
        assertEquals(LocalDate.of(2026, 10, 3), cercaDeMedianoche.validarFecha("2026-10-03"));
        assertThrows(IllegalArgumentException.class, () -> cercaDeMedianoche.validarFecha("2026-10-04"));
    }

    @ParameterizedTest
    @ValueSource(ints = {1,2,3,4,5,6,7,8,9,10,11,12})
    void agrupaDesdeElPrimerDiaLaborable(int numeroMes) throws Exception {
        YearMonth mes = YearMonth.of(2026, numeroMes);
        when(repository.listar(mes)).thenReturn(List.of());
        var dias = service.resumen(mes);
        LocalDate primero = mes.atDay(1);
        if (primero.getDayOfWeek() == DayOfWeek.MONDAY) primero = primero.plusDays(1);
        assertEquals(primero, dias.get(0).fecha());
        for (int i = 0; i < dias.size(); i++) {
            assertEquals(i / 6 + 1, dias.get(i).semana());
            assertNotEquals(DayOfWeek.MONDAY, dias.get(i).fecha().getDayOfWeek());
            assertNull(dias.get(i).propina());
            if (i > 0) assertTrue(dias.get(i).fecha().isAfter(dias.get(i - 1).fecha()));
        }
        for (int inicio = 0; inicio < dias.size(); inicio += 6) {
            var bloque = dias.subList(inicio, Math.min(inicio + 6, dias.size()));
            assertEquals(bloque.size(), bloque.stream().map(d -> d.fecha().getDayOfWeek()).distinct().count());
        }
    }

    @Test
    void incluyeFebreroBisiestoYDistingueCeroDeAusencia() throws Exception {
        var mes = YearMonth.of(2024, 2);
        var cero = new Propina(mes.atDay(1), 0, 1);
        when(repository.listar(mes)).thenReturn(List.of(cero));
        var dias = service.resumen(mes);
        assertEquals(25, dias.size());
        assertEquals(cero, dias.get(0).propina());
        assertNull(dias.get(1).propina());
    }

    @Test
    void guardarDelegaInsercionYCorreccionSinSobrescribir() throws Exception {
        var fecha = LocalDate.of(2026, 10, 1);
        when(repository.insertar(fecha, 0)).thenReturn(true);
        assertTrue(service.guardar(fecha.toString(), "0", null).guardada());
        when(repository.corregir(fecha, 10000, 1)).thenReturn(false);
        var actual = new Propina(fecha, 20000, 2);
        when(repository.buscar(fecha)).thenReturn(Optional.of(actual));
        assertEquals(actual, service.guardar(fecha.toString(), "100", 1L).anterior().orElseThrow());
        assertThrows(IllegalArgumentException.class, () -> service.guardar(fecha.toString(), "100", 0L));
        verify(repository, never()).corregir(fecha, 10000, 0);
    }
}
