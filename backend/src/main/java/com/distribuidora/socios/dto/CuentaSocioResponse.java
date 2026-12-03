package com.distribuidora.socios.dto;

import java.util.List;

/** El socio con su saldo y los movimientos, del más reciente al más viejo. */
public record CuentaSocioResponse(SocioResponse socio, List<MovimientoSocioResponse> movimientos) {
}
