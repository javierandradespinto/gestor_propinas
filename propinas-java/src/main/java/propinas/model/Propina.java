package ar.javier.propinas.model;

import java.time.LocalDate;

/** Un registro persistido. El dinero se expresa en centavos, no en double. */
public record Propina(LocalDate fecha, long centavos, long version) {}
