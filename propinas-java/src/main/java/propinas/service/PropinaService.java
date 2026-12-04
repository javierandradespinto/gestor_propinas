package ar.javier.propinas.service;

import ar.javier.propinas.model.Propina;
import ar.javier.propinas.repository.PropinaRepository;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.*;
import java.util.*;

/** Reglas del negocio: dinero, jornada y bloques mensuales. */
public final class PropinaService {
    private final PropinaRepository repository;
    private final Clock clock;
    public PropinaService(PropinaRepository repository, Clock clock) {
        this.repository = repository; this.clock = clock;
    }

    public record Resultado(boolean guardada, Optional<Propina> anterior) {}
    public record Dia(LocalDate fecha, int semana, Propina propina) {}

    public LocalDate validarFecha(String texto) {
        LocalDate fecha;
        try { fecha = LocalDate.parse(texto); }
        catch (RuntimeException e) { throw new IllegalArgumentException("La fecha debe ser válida (AAAA-MM-DD)."); }
        if (fecha.getYear() < 2000 || fecha.getYear() > 9999)
            throw new IllegalArgumentException("El año debe estar entre 2000 y 9999.");
        if (fecha.getDayOfWeek() == DayOfWeek.MONDAY)
            throw new IllegalArgumentException("Los lunes no forman parte de tu calendario laboral.");
        if (fecha.isAfter(LocalDate.now(clock)))
            throw new IllegalArgumentException("No podés registrar una propina de una fecha futura.");
        return fecha;
    }

    public long convertirCentavos(String texto) {
        // Se admite 8500, 8500.50 o 8500,50; sin separadores de miles.
        if (texto == null || !texto.matches("[0-9]{1,10}([.,][0-9]{1,2})?"))
            throw new IllegalArgumentException("Ingresá un monto sin separadores de miles y con hasta dos decimales.");
        long centavos = new BigDecimal(texto.replace(',', '.')).movePointRight(2).longValueExact();
        if (centavos > 100000000000L)
            throw new IllegalArgumentException("El monto máximo por día es $1.000.000.000.");
        return centavos;
    }

    public Resultado guardar(String fechaTexto, String montoTexto, Long version) throws SQLException {
        LocalDate fecha = validarFecha(fechaTexto);
        long centavos = convertirCentavos(montoTexto);
        if (version != null && version < 1) throw new IllegalArgumentException("Versión inválida.");
        boolean guardada = version == null ? repository.insertar(fecha, centavos)
                : repository.corregir(fecha, centavos, version);
        return new Resultado(guardada, guardada ? Optional.empty() : repository.buscar(fecha));
    }

    public List<Dia> resumen(YearMonth mes) throws SQLException {
        if (mes.getYear() < 2000 || mes.getYear() > 9999) {
            throw new IllegalArgumentException("Mes fuera de rango.");
        }

        Map<LocalDate, Propina> porFecha = new HashMap<>();

        for (Propina propina : repository.listar(mes)) {
            porFecha.put(propina.fecha(), propina);
        }

        List<Dia> dias = new ArrayList<>();
        int indiceLaborable = 0;

        for (int numeroDia = 1;
             numeroDia <= mes.lengthOfMonth();
             numeroDia++) {

            LocalDate fecha = mes.atDay(numeroDia);

            // Los lunes no se incluyen en la tabla.
            if (fecha.getDayOfWeek() == DayOfWeek.MONDAY) {
                continue;
            }
            // Cada bloque empieza tras seis días laborables, desde el primero del mes.
            int semana = indiceLaborable / 6 + 1;
            indiceLaborable++;
            dias.add(new Dia(
                    fecha,
                    semana,
                    porFecha.get(fecha)
            ));
        }
        return dias;
    }
}
