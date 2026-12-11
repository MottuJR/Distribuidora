package com.distribuidora.compras.dto;

import com.distribuidora.compras.EstadoCompra;
import com.distribuidora.pedidos.dto.FaltanteResponse;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Recepción: recepcionIniciada cuando se cargó el remito (o se empezó a mano). pendientes = productos
 * con faltante sin resolver o con extra sin decidir; con 0 se puede cerrar la recepción.
 * totalRecibido = lo que se le debe al mayorista (lo recibido menos lo devuelto, al precio del remito).
 */
public record CompraResponse(
        Long id,
        Long proveedorId,
        String proveedorNombre,
        Long listaId,
        EstadoCompra estado,
        Instant fecha,
        String usuarioNombre,
        Instant fechaConfirmada,
        boolean tieneExcelOriginal,
        long totalBultos,
        BigDecimal totalCosto,
        long unidadesSobrantes,
        long unidadesFaltantes,
        List<ItemCompraResponse> items,
        Instant fechaRecibida,
        String remitoNumero,
        BigDecimal remitoTotal,
        boolean tieneRemitoPdf,
        boolean recepcionIniciada,
        BigDecimal totalRecibido,
        long pendientes,
        List<SinProducto> sinProducto,
        List<FaltanteResponse> faltantes,
        /** El proveedor vende por unidad: se pueden comprar unidades sueltas. */
        boolean vendeSuelto,
        /** Compra para el depósito: productos cargados a mano, no de la lista de la semana; todo va al stock. */
        boolean deposito,
        /** La nota de crédito que generó esta compra (lo cobrado y no mandado), o null. */
        NotaCreditoProveedorResponse notaCredito,
        /** Notas de crédito del proveedor (de otras compras) que todavía se pueden aplicar en esta. */
        List<NotaCreditoProveedorResponse> creditosDisponibles,
        /** Las aplicadas en esta compra: se restan de lo que hay que pagar. */
        List<NotaCreditoProveedorResponse> notasAplicadas,
        /** Lo que hay que pagarle: el total del remito (o lo recibido, o lo estimado) menos las notas aplicadas. */
        BigDecimal totalAPagar
) {


    /** Renglón del remito que no está en la lista del proveedor. */
    /** sugeridoId/sugeridoNombre: un producto del proveedor con alguno de esos códigos (no está en la lista de la semana). */
    public record SinProducto(Long id, String codigos, String descripcion, int unidadesPorBulto, int bultos, BigDecimal precioUnitario,
                              Long sugeridoId, String sugeridoNombre) {
    }
}
