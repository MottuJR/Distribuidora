package com.distribuidora.listas;

public enum EstadoLista {
    /** Es la que se ofrece a los clientes esta semana. Como mucho una por proveedor. */
    VIGENTE,
    /** Ya no se ofrece. No se borra porque los pedidos tomados con ella la referencian. */
    RETIRADA,
    /** Armada a mano para una compra al depósito (productos que no vienen en la lista semanal). No se ofrece a los clientes. */
    DEPOSITO
}
