package com.distribuidora.reportes.dto;

/** Cómo se agrupa la evolución en el tiempo. */
public enum Agrupacion {
    DIA("day"), SEMANA("week"), MES("month");

    private final String sql;

    Agrupacion(String sql) {
        this.sql = sql;
    }

    /** Unidad para date_trunc / generate_series de PostgreSQL. */
    public String sql() {
        return sql;
    }
}
