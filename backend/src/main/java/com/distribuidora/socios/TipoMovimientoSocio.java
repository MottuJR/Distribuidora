package com.distribuidora.socios;

/**
 * Lo que se carga a mano en la cuenta de un socio. El signo es sobre "nos debe": +1 suma a lo que
 * nos debe, -1 suma a lo que le debemos.
 */
public enum TipoMovimientoSocio {
    PRESTAMO("Nos prestó", -1),
    DEVOLUCION("Le devolvimos", 1),
    ENTREGA_COBRADO("Nos entregó lo cobrado", -1),
    PAGO_GASTO("Pagó un gasto", -1);

    private final String etiqueta;
    private final int signo;

    TipoMovimientoSocio(String etiqueta, int signo) {
        this.etiqueta = etiqueta;
        this.signo = signo;
    }

    public String getEtiqueta() { return etiqueta; }
    public int getSigno() { return signo; }
}
