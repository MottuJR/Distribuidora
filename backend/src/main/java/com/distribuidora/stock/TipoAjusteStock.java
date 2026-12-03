package com.distribuidora.stock;

/**
 * Qué fue un ajuste a mano del depósito. PERDIDA y FALTANTE salen y cuentan como pérdida (al costo);
 * SOBRANTE entra y la descuenta; STOCK_INICIAL (ya estaba) entra y ERROR_CARGA va para cualquier lado sin tocar la plata.
 */
public enum TipoAjusteStock {
    PERDIDA(-1, true, "pérdida"),
    FALTANTE(-1, true, "faltante al contar"),
    SOBRANTE(1, true, "sobrante al contar"),
    STOCK_INICIAL(1, false, "ya estaba en el depósito"),
    ERROR_CARGA(0, false, "error de carga");

    /** -1 solo sale, 1 solo entra, 0 cualquiera. */
    private final int sentido;
    private final boolean cuentaEnLaPlata;
    private final String etiqueta;

    TipoAjusteStock(int sentido, boolean cuentaEnLaPlata, String etiqueta) {
        this.sentido = sentido;
        this.cuentaEnLaPlata = cuentaEnLaPlata;
        this.etiqueta = etiqueta;
    }

    public boolean admite(int cantidad) {
        return sentido == 0 || Integer.signum(cantidad) == sentido;
    }

    public boolean cuentaEnLaPlata() { return cuentaEnLaPlata; }

    public String etiqueta() { return etiqueta; }
}
