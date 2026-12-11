# Sistema Distribuidora — Documento de diseño

Estado: v0.8 (2026-12-02). Implementado: 3.9 Empleados (pagos y consumos; sin sueldo devengado), 3.10 Gastos y reportes, 3.6 Stock del depósito, 3.1 Proveedores y listas, 3.2 Catálogo, 3.3 Precios de venta, 3.4 Pedidos (sin EN_REPARTO todavía), 3.7 Clientes y cuenta corriente, 3.8 Cobros, 3.5 Cierre de pedidos y compra al proveedor (falta la recepción). Basado en el ERP de panadería (`MottuJR/ERP`): mismo stack y arquitectura.

## 1. Flujo semanal del negocio

```
Lun: llegan las listas de los proveedores (Mariano Max, Baggio, ...)
      → se importan → se arma el catálogo de venta de la semana
Lun–Mar tarde: vendedores toman pedidos de clientes con ese catálogo
Mar tarde: CIERRE de toma de pedidos
      → compra sugerida por proveedor (unidades pedidas redondeadas a bulto)
      → se le compra a cada proveedor
Entrega del proveedor: llega la mercadería + PDF con lo realmente facturado
      → se compara pedido vs. entregado → se ajustan pedidos/remitos de clientes
Reparto: el vendedor/repartidor entrega con remito y cobra (o queda a cuenta)
Sobrantes de bulto: se intentan vender; lo que no, queda en stock
```

## 2. Roles

| Rol | Puede |
|---|---|
| `DUENO` | Todo: configuración, precios, gastos, empleados, reportes. También vende y reparte. |
| `DEPOSITO` | Importar listas, recepción de mercadería, stock, consumos. |
| `VENDEDOR` | Tomar pedidos, repartir, cobrar, ver sus clientes. (Vendedor = repartidor.) |
| `CLIENTE` | Ver su historial de pedidos, remitos y saldo. (Pedido online por WhatsApp/link: fuera de alcance por ahora.) |

## 3. Módulos

### 3.1 Proveedores y listas semanales
- **Corregir el formato de un producto de lista en PDF (2026-12-09)**: ya no se bloquea si el producto está en pedidos. `CorreccionFormatoService` (paquete pedidos, para no crear un ciclo ListaService↔PedidoService) atiende `PUT /api/listas/{id}/formato` y `PUT /api/productos/{id}` (nuevo campo `precioPorBulto` en el request y la respuesta): aplica `ItemLista.confirmarFormato` y, si cambió unidades por bulto o por caja/unidad, `PedidoService.corregirFormatoDeItem` corrige las líneas de pedidos PENDIENTES (mantiene bultos y sueltas, `ItemPedido.corregirFormato` recalcula unidades y costo, y el precio de lista con los márgenes del cliente; precio propio/descuento se respetan). Queda en la auditoría de cada pedido.
- **Proveedor**: datos básicos. Se pueden agregar más.
- **Importación de lista** (Excel, una por proveedor, por separado): columnas código de barras, descripción, presentación, unidades por bulto, **precio por unidad**.
- **Formato de Mariano Max** (archivos `LISTA 2*.xlsx`, unos 2.250 productos por semana): 3 hojas (`ALMACEN`, `BEBIDAS`, `LIMP Y PERF`) con las columnas `Descripción | Presentación | U. x Bulto | PRECIO | Bultos x Pallet | Bultos x Base Pallet | Stock CD | Código de Barra | PEDIDO`. El precio viene con 4 decimales.
  - La hoja se guarda como **rubro** del producto (sirve para filtrar y para asignar categorías en lote). Las categorías las arma la distribuidora.
  - `Stock CD`: **se ignora** (decisión del dueño, 2026-12-02): a veces marca "No" productos que sí tienen. Se ofrece toda la lista de la semana.
  - De una semana a otra entran y salen unos 200 productos y cambian de precio entre 150 y 400.
  - La columna `PEDIDO` viene vacía. La distribuidora la completa y le devuelve el Excel al mayorista: es el pedido de compra. El sistema va a generar ese archivo al cerrar la toma de pedidos (ver 3.5).
- **Baggio** manda la lista en **PDF** (unos 350 productos): renglones `código(5 dígitos) descripción precio`, agrupados en familias de 3, 6 y 9 dígitos (la de 6 es el rubro). Las filas repetidas al cambiar de página se saltean. Se lee con PDFBox (texto ordenado por posición).
  - El PDF no trae unidades por caja y el precio a veces es por unidad y a veces por caja. **Decisión del dueño (2026-12-02)**: se revisa **una vez** por producto. El sistema adivina desde la descripción (`N X medida`, `X N UN`, ...; precio por caja si es ≥ 2.200 y da ≥ 150 por unidad) y el dueño confirma o corrige. Queda en el producto (`precio_por_bulto`); Baggio no cambia si un producto es por caja o por unidad, así que las semanas siguientes se usa lo guardado con el precio nuevo y solo se revisan los nuevos.
  - Mientras un producto está **a confirmar** no se ofrece. No se puede cambiar el formato si ya hay pedidos con ese producto de esa lista.
  - Se identifica por el **código interno** de Baggio. A futuro se le pidió agregar el código de barras, para comparar con Mariano Max.
- Cada importación crea una `ListaProveedor` (proveedor, fecha, estado) con sus ítems.
- Estados de la lista: `VIGENTE` (es la que se ofrece al cliente) → `RETIRADA`. Cuando ya no hace falta, la lista se **retira**: deja de ofrecerse, pero no se borra físicamente porque los pedidos ya tomados la referencian. Una sola lista vigente por proveedor; cargar la nueva retira la anterior.
- La primera vez que aparece un producto, se carga con el nombre del Excel.
- **Revisión de productos nuevos**: al importar, los productos que no estaban en nuestra base quedan marcados como `A_REVISAR` y aparecen en una bandeja para chequearlos (nombre, categoría, unidades por bulto) y marcarlos como revisados.
- Al importar, cada fila se cruza con el catálogo por **(proveedor, código de barras)**:
  - existe → se actualiza costo/unidades por bulto; si la descripción cambió, se muestra como diferencia y se conserva el nombre nuestro (se puede aceptar el nuevo);
  - no existe → alta en el catálogo, sin categoría (queda para clasificar).
- Vista previa antes de confirmar: nuevos, cambios de precio, cambios de nombre, productos que dejaron de venir.

- **Margen por proveedor (2026-12-09, V29)**: `proveedores.margen_porcentaje` (null = general). `PrecioService` lo usa después de la categoría y antes del general (`OrigenMargen.PROVEEDOR`). Se edita en Configuración con `PUT /api/proveedores/{id}/margen` (aparte del PUT del proveedor, que no lo toca); queda en la auditoría. Los pedidos ya tomados no cambian.
- **Auditoría sin límite de texto (2026-12-10, V30)**: `registro_auditoria.detalle` pasó de VARCHAR(500) a TEXT. Un pedido con ~7 o más líneas con precio especial o descuento armaba un detalle más largo y el pedido no se podía guardar (409 "la operación viola una restricción de los datos").
- **Recepción: agregar lo que llegó a mano (2026-12-10)**: `POST /api/compras/{id}/recepcion/productos` {productoId, bultos, unidades, costoUnitario?}. Busca el `ItemLista` del producto en la lista de la compra (en la compra para el depósito lo crea con `ListaService.itemDeposito`); suma a `unidadesRecibidas` (crea el `ItemCompra` con 0 comprado si no estaba) y fija `costoRemito` si viene. Requiere la recepción empezada.
- **Remito PDF con unidades por bulto cortadas (2026-12-10)**: cuando la celda "Unid. x Bulto" no entra (ej. "216,00" del jugo Arcor), PDFBox la parte en "216,0" y una línea "0". El renglón acepta ahora 0, 1 o 2 decimales y un número suelto en la línea de códigos no se suma a la descripción; antes esos renglones se salteaban y sus códigos se pegaban al producto anterior.
- **Notas de crédito de proveedores (2026-12-10, V31)**: `items_compra.cobrado_sin_mandar` (lo marca el dueño por producto: cobrado en el remito y no mandado, distinto de lo que no vino ni se cobró). `NotaCreditoProveedorService.sincronizar` rearma la nota de la compra (una por compra, renglones al precio del remito); sin nada marcado se borra. Se aplica en otra compra del mismo proveedor (`POST/DELETE /api/compras/{id}/notas-credito/{notaId}`) y `CompraResponse.totalAPagar` = total del remito (o lo recibido, o lo estimado) menos las aplicadas. Aplicada, la compra de origen no puede cambiar lo marcado, recargar el remito ni deshacer la recepción. `GET /api/compras/notas-credito/pendientes`. Marcar N baja `unidades_recibidas` en la diferencia con lo marcado antes (no se marca más de lo que figura como llegado); al revés, si después se carga que llegó más (`fijarLlego`, en la recepción o en "Agregar algo que llegó"), lo marcado baja para que llegó + no mandado no pase de lo que figuraba. Sin remito PDF, `totalAPagar` = lo recibido + lo cobrado y no mandado (se le paga lo que cobró; vuelve con la nota); con la recepción cerrada recalcula lo que fue al depósito y lo corrige con un movimiento COMPRA de esa compra (`StockService.corregirCompra`; si ya no está, o si dejaría faltante para los clientes, no deja). Pantallas: en la recepción, "Cobrado y no vino" por producto (modal con unidades y cuánto queda como llegado); `NotasCreditoCompra` en la compra (la propia con su estado, las disponibles con Aplicar, las aplicadas con Desaplicar y el total a pagar); en Compras, la tarjeta "Notas de crédito a favor" con las pendientes.
- **Reabrir la recepción (2026-12-10)**: `POST /api/compras/{id}/recepcion/reabrir` (compra RECIBIDA). `StockService.revertirCompra` saca del depósito el neto de los movimientos COMPRA de esa compra; si parte ya se vendió o usó (stock menor), o si después de recibir se sacaron unidades de pedidos al depósito ("Sacado del pedido…", se contarían dos veces), no deja; tampoco si ya se entregó algún pedido con productos de la compra (lista cuáles). La compra vuelve a CONFIRMADA con todo lo cargado; al cerrarla de nuevo se recalculan stock y costos.

- **Imprimir varios remitos (2026-12-10)**: solo frontend. `RemitosPage` (`/pedidos/remitos?ids=1,2,3`) trae cada pedido de a 4 y su cliente (una vez por cliente) y repite el componente `Remito`; en impresión cada `.remito-hoja` empieza hoja nueva (`break-before: page`). El botón de Pedidos pasa los ids de la lista filtrada sin cancelados.

- **Recibir lo que el remito trae fuera de la lista (2026-12-10)**: `POST /api/compras/{id}/recepcion/sin-producto/{renglonId}` {productoId | null}. Sin producto, busca uno del proveedor con esos códigos (`ProductoService.porCodigos`, con o sin ceros) o lo crea con los datos del renglón. `CompraService.itemParaRecibir`: el ítem de la lista de la compra; si no está, en la compra para el depósito se agrega a su lista y en la de la semana a una **lista aparte** en estado DEPOSITO (no se ofrece a los clientes ni aparece en Listas), reutilizada mientras la compra tenga ítems ahí. Entra con comprado 0 y lo del remito como recibido (extra → STOCK/DEVUELTO), y el renglón se borra. `SinProducto` trae id y el sugerido. Al volver a cargar el remito, esos ítems se reconocen por código; además los ítems no comprados se reusan en vez de borrarse y crearse (chocaba con `uq_items_compra`, también con productos de la lista traídos por un remito anterior). "Agregar algo que llegó" usa el mismo `itemParaRecibir`.

### 3.2 Catálogo histórico de productos
- **Costo editable (2026-12-09)**: `ActualizarProductoRequest.costoUnitario` (opcional). `CorreccionFormatoService.actualizarProducto` lo aplica después de una eventual corrección de formato, comparando al centavo: `productos.costo_unitario`, los `items_lista` de listas vigentes (`ListaService.cambiarCostoVigente`) y `stock.costo_unitario` (`StockService.cambiarCosto`). El precio de venta no se guarda: sale de costo + margen. Los pedidos ya tomados no cambian.
- Todos los productos que alguna vez vinieron en una lista, aunque esta semana no estén.
- Campos: proveedor, código de barras, nombre (editable, nuestro), presentación, unidades por bulto, categoría, último costo, historial de costos por lista.
- **Categorías**: las arma la distribuidora (ABM propio).
- Un producto está **disponible para vender** solo si figura en la lista vigente de su proveedor, o si tiene stock.

### 3.3 Precios de venta
- Precio de venta = costo por unidad × (1 + margen %), **con centavos** (sin redondear a $10 o $50). El precio del bulto es el precio unitario por las unidades del bulto.
- Margen con prioridad: **especial del cliente para ese proveedor** > **por producto** > **por categoría** > **general** (pantalla Configuración, solo el dueño). Los cambios de margen quedan auditados.
- Margen especial por cliente y proveedor (pedido del dueño 2026-12-03: EMACOR paga 2% en Mariano Max y otro % en Baggio): tabla `margenes_cliente`, se edita en la ficha del cliente (solo el dueño). Se aplica a los productos de la lista y a los del depósito cuando se le toma un pedido a ese cliente; las líneas ya guardadas conservan su precio. Para aplicarlo a un pedido pendiente ya tomado, el dueño usa **Recalcular precios** (GET `/api/pedidos/{id}/precios-actuales` muestra los precios de hoy sin guardar; se aplican al guardar con `recalcularPrecios: true`, queda en la auditoría). Recalcula todo con los márgenes actuales, no solo el especial.
- Margen especial por cliente y categoría (2026-12-03, ej. EMACOR: Sodas y bidones 3% dentro de Mariano Max al 2%): misma tabla `margenes_cliente` con `categoria_id` (V23); cada fila es de un proveedor o de una categoría. La categoría gana sobre el proveedor (`MargenesCliente.para`). Se eligió usar las categorías normales y no grupos aparte: un solo concepto, y una categoría sin margen propio no cambia precios de nadie. Límite: un producto tiene una sola categoría; si hiciera falta que esté en dos agrupaciones, se migra cada categoría a un grupo con sus mismos productos.
- El vendedor ve solo precios de venta: el backend no le manda costos ni márgenes.
- El precio queda congelado en cada línea del pedido al momento de tomarlo.

### 3.4 Pedidos de clientes
- **Precio especial por línea (2026-12-09, V27)**: `items_pedido.precio_lista` (el del sistema), `precio_manual` (null = el de lista) y `descuento_porcentaje` (0 a < 100). `precio_unitario` sigue siendo el que se cobra = (manual o lista) × (100 − desc) / 100, redondeado al centavo; subtotales, reportes, notas de crédito y roturas usan ese. Solo el DUENO puede mandar `precioUnitario`/`descuentoPorcentaje` en `ItemPedidoRequest`; de otro rol se ignoran y la línea conserva lo suyo. Un precio igual al de lista cuenta como sin precio propio. Recalcular cambia `precio_lista` y reaplica.
- Los toma el vendedor sobre el catálogo de la semana (todos los proveedores juntos).
- Cada línea: producto + cantidad en **bultos y/o unidades**; internamente se guarda en unidades.
- Estados: `BORRADOR` → `CONFIRMADO` → `EN_REPARTO` → `ENTREGADO` (o `CANCELADO`).
- Se puede modificar después del cierre si el proveedor no entregó algo (queda auditado).
- **Remito** imprimible/PDF por pedido, con lo efectivamente entregado.
- Historial de pedidos por cliente (trazabilidad).
- **Roturas en el reparto (2026-12-08, V25 `roturas_pedido`)**: solo con el pedido PENDIENTE; baja la línea (o la saca) sin mover stock y guarda precio y costo. La vista `gastos_efectivos` las suma como "Pérdidas de mercadería" al costo. Deshacer recrea la línea con su precio. Entregado → 409: va por nota de crédito.
- **Notas de crédito a clientes (2026-12-08, V26 `notas_credito`, `items_nota_credito`)**: solo el dueño por ahora (habilitarla al vendedor es cambiar el `@PreAuthorize` y limitarla a sus pedidos). Ítems por `clave` de línea de un pedido ENTREGADO, al precio y costo de la línea, tope = vendido − lo de notas vigentes. Destino DEPOSITO → movimiento de stock `DEVOLUCION` (+, crea el stock si no había) ; PERDIDA → `gastos_efectivos`. `monto_libre` opcional; total > 0. Anular revierte el stock (falla si ya se usó). Lo vendido de Reportes sale de la vista `lineas_venta` (líneas de pedidos no cancelados + ítems y montos libres de notas vigentes en negativo, con el vendedor del pedido). Pendiente: notas de crédito de proveedores.

### 3.5 Compras a proveedores y recepción
- **Compra para el depósito (2026-12-09, V28)**: reutiliza todo el circuito de compras. Cada una tiene su propia `listas_proveedor` con estado `DEPOSITO` (no se ofrece a clientes, no aparece en Listas de proveedores ni en la semana, no choca con el índice de una vigente por proveedor) y sus `items_lista` se arman desde el producto (`ListaService.itemDeposito`). Endpoints: `POST /api/compras/deposito`, `PUT /api/compras/{id}/deposito/productos` (agrega o cambia bultos/unidades/costo), `DELETE …/deposito/productos/{itemListaId}`; `DELETE /api/compras/{id}` en borrador borra compra y lista. Sin pedidos de clientes, al cerrar la recepción todo va a stock y `productos.costo_unitario` toma el costo real. Alta a mano de productos: `POST /api/productos` (código opcional → `MAN-%06d` con el id; código repetido del mismo proveedor = 409).
- Al cierre (martes tarde) el sistema arma la **compra sugerida por proveedor**: suma de unidades pedidas, redondeada hacia arriba al bulto, mostrando el sobrante por producto.
  - Los bultos se **consolidan entre pedidos**: cada cliente pide en unidades y el bulto se arma con la suma. Ej.: bulto de 12; cliente A pide 6 u. y cliente B pide 6 u. → se compra 1 bulto, sin sobrante. Si A pide 6 y B pide 4 → 1 bulto y sobran 2 u.
  - El sobrante se muestra antes de comprar, para intentar venderlo (ofrecérselo a algún cliente). Lo que no se venda entra a stock cuando llega la mercadería.
  - **Implementado (bultos abiertos)**: durante la semana, debajo de Pedidos y al tomar un pedido, se ven los productos con bulto incompleto y cuánto falta para cerrarlo; al tomar un pedido, "Completar" suma lo que falta.
  - **Quién pidió (2026-12-08)**: `BultoConsolidado.quienes` (pedido, cliente, bultos y unidades; el vendedor recibe solo los suyos), en Bultos abiertos de Pedidos y de Compras. Se probó un aviso de "cantidades raras" comparando con el historial y se descartó: lo que se quiere es ver los medios bultos y quién los pidió.
  - La columna `PEDIDO` del Excel de Mariano Max va **en bultos**.
  - **Implementado (compra)**: cerrar pedidos por lista → compra BORRADOR con bultos sugeridos (hacia arriba) → ajuste manual por producto (sobrante/faltante y pedidos afectados) → Excel original con PEDIDO completo → CONFIRMADA. Reabrir descarta el borrador. *Pendiente del dueño*: si por defecto conviene comprar de más o recortar.
  - **Proveedores que venden por unidad** (`vende_suelto`, ej. Baggio): la compra sugiere exactamente lo pedido (bultos + unidades sueltas, `items_compra.unidades_sueltas`) y el dueño puede subir a medio bulto o bulto. El pedido se manda en una **planilla** (código, descripción, precio x unidad, U. x bulto, bultos, unidades sueltas, total unidades, total), la misma que se usa cuando el proveedor no tiene Excel original.
  - El dueño puede ajustar los bultos antes de generar el pedido al mayorista (por ejemplo, comprar 1 bulto en vez de 2 si sobran 11 u.); si compra menos de lo pedido, el sistema avisa qué pedidos quedan cortos.
- **Implementado (recepción, 2026-12-02).** Con la compra CONFIRMADA, cuando llega el pedido:
  - Se carga el **remito en PDF** del mayorista (formato Mariano Max: "Presupuesto Nº", renglones `código - descripción  u.x bulto  bultos  precio x unidad  monto`, más códigos debajo del mismo producto e "Importe total"). Cada renglón se busca por código de barras (sin ceros adelante) en la lista de la compra; si no se compró pero está en la lista, se agrega con 0 bultos (vino de más); si no está en la lista, se avisa ("sin producto": no se puede vender ni guardar). Lo comprado que no figura en el remito queda en 0 (no llegó). Se puede volver a cargar. Sin PDF, **a mano**: se da por hecho que llegó todo lo comprado y se corrige.
  - Por producto se ve lo pedido por los clientes, lo comprado, lo que llegó (editable) y el **precio del remito** contra el de la lista (% de variación; menos de 0,05 % se toma como igual por redondeo).
  - **Faltantes** (decisión del dueño: elige cada vez): si llegó menos de lo que pidieron los clientes, el dueño elige a qué pedidos pendientes sacarle cuántas unidades. Queda registrado (`faltantes_pedido`) y se puede deshacer; el pedido y su remito muestran "no vino del proveedor (no se cobra)".
  - **Lo que vino de más** (decisión del dueño: se decide cada vez): al depósito o se devuelve, producto por producto o todo junto al depósito.
  - **Precio** (decisión del dueño): al cliente se le cobra el precio acordado; el costo pasa a ser el del remito (en las líneas de pedidos, para la ganancia real, y en lo que entra al depósito).
  - **Cerrar recepción** exige que no falte nada para los clientes y que lo de más esté decidido. Lo que sobra (llegó − pedido − devuelto) entra al stock y la compra pasa a RECIBIDA. Se muestra el total del remito contra el total de lo recibido (lo que se paga).

### 3.6 Stock
- **Implementado (2026-12-02).** Un solo depósito. Tabla `stock` (cantidad por producto, costo de lo último que entró) y `movimientos_stock` (COMPRA, PEDIDO, AJUSTE, con saldo).
- Entra al **cerrar la recepción** de la compra: lo que llegó − lo pedido por los clientes − lo devuelto, al costo del remito. (Las compras confirmadas antes de la recepción ya lo habían mandado al confirmar y quedaron como RECIBIDA.)
- Después de recibir (2026-12-09): bajar, quitar o cancelar en un pedido PENDIENTE una línea de lista cuyo ítem está en una compra RECIBIDA (`items_compra` + `compras.estado`) mete la diferencia al stock (`StockService.ingresarDesdePedido`, movimiento PEDIDO, costo de la línea). Las roturas no: son pérdida.
- Al tomar un pedido hay una sección **Stock del depósito**, aparte de la lista semanal (decisión del dueño: no ofrecer lo que no hay). Las líneas `desde_stock` no apuntan a la lista, no cuentan para la compra ni para los bultos abiertos, descuentan stock al guardar el pedido (con bloqueo de fila) y lo devuelven al bajar, quitar o cancelar.
- Se pueden vender aunque no estén en la lista de la semana. Precio: el de la lista de la semana si el producto viene en ella (decisión del dueño); si no, el costo con que entró + margen actual. El costo de la línea es el del stock.
- Ajustes a mano con motivo y tipo (`movimientos_stock.tipo_ajuste`, V22): PERDIDA y FALTANTE solo salen, SOBRANTE y STOCK_INICIAL solo entran, ERROR_CARGA va para cualquier lado. Se guarda el costo unitario del momento (`costo_unitario`); la vista `gastos_efectivos` suma PERDIDA/FALTANTE/SOBRANTE como categoría "Pérdidas de mercadería" (−cantidad × costo, el sobrante resta), así entran en gastos, neto y serie de Reportes. STOCK_INICIAL y ERROR_CARGA no tocan la plata. Los ajustes anteriores a V22 quedaron como STOCK_INICIAL (entradas) o ERROR_CARGA (salidas), sin efecto contable.

### 3.7 Clientes y cuenta corriente
- Datos básicos, **ninguno obligatorio** salvo el nombre: nombre/comercio, teléfono, dirección, CUIT, notas.
- Cuenta corriente: saldo = pedidos entregados − pagos − notas de crédito vigentes. Puede quedar deuda o saldo a favor.
- Historial de pedidos, remitos y pagos.

### 3.8 Cobros
- Un pago puede combinar **efectivo + una o más transferencias**.
- Cada transferencia: cuenta destino (de la distribuidora o de terceros conocidos, ABM de cuentas), fecha, monto y **comprobante adjunto** (imagen/PDF).
- Cada pago queda registrado con quién lo cobró.
- **Anulación por parte (decidido 2026-12-03)**: se puede anular solo el efectivo o una transferencia de un cobro (p. ej. el cliente transfirió a la cuenta equivocada). cobros.total pasa a ser lo vigente; cada parte anulada guarda motivo, fecha y quién, y se sigue viendo tachada con su monto en la cuenta corriente y en la del socio. Anular la última parte vigente anula el cobro entero.
- **Socios (decidido 2026-12-03)**: las cuentas son de socios que también prestan plata. Cada socio lleva saldo (+ nos debe / − le debemos): cobros por transferencia a sus cuentas (+, automático), gastos pagados por transferencia desde ellas (−, automático), y a mano: nos prestó (−), le devolvimos (+), nos entregó lo cobrado (−), pagó un gasto (−). Los dueños se marcan y no llevan saldo. Socios sin cuenta para los que prestan en efectivo. Solo el dueño lo ve.

### 3.9 Empleados
- Pago **semanal**. Cuenta por empleado con movimientos: sueldo devengado, pagos, adelantos, deudas, **consumos de depósito**.
- Los consumos se anotan; el dueño decide si los descuenta o los anula (con trazabilidad, nada se borra).
- Los pagos y descuentos impactan en ingresos/egresos.
- Implementado: cada empleado es un usuario (no cliente). Los pagos son gastos de la categoría de sueldos con empleado y tipo (sueldo o adelanto). Los consumos salen **solo del stock del depósito**, valuados al costo + un margen por empleado (hoy 0). Estados: pendiente → descontado (en un pago; si el pago se anula vuelve a pendiente), bonificado (cuenta como gasto al costo) o anulado (vuelve al depósito). Cada empleado ve su cuenta en "Mi cuenta" y desde ahí se anota lo que saca del depósito (2026-12-08: GET `/api/mi-cuenta/deposito`, POST `/api/mi-cuenta/consumos`, siempre a su nombre y con fecha de hoy). Falta: sueldo devengado (cuánto le corresponde por semana).

### 3.10 Gastos y finanzas
- Gastos con categoría (transporte, luz, alquiler, etc.), fecha, monto, medio de pago.
- Comprobante de gastos y sueldos por transferencia (2026-12-08, V24 `gastos.comprobante_id`, misma tabla `comprobantes` que cobros y socios): POST `/api/gastos/{id}/comprobante`; se borra si el gasto pasa a otro medio. Aparece también en la cuenta del socio dueño de la cuenta de origen.
- Panel de rendimiento por **día / semana / mes**: ingresos (cobros), egresos (compras, gastos, sueldos), deuda de clientes, lo que se les debe a empleados. Se pueden activar o desactivar series para comparar.
- Gráficos: productos más vendidos, margen por producto/categoría, evolución de ingresos y egresos.
- Reportes calculados al vuelo (no se persisten), igual que en el ERP base.

## 4. Fuera de alcance (por ahora)
- Pedidos por WhatsApp o link para clientes.
- Precios distintos por cliente.
- Facturación electrónica (ARCA): el modelo de pedido/remito tiene que permitir agregarla después.
- Varios depósitos, lotes, vencimientos.

## 5. Pendientes
- [ ] Excel original de cada proveedor (el ejemplo recibido, "LISTA ALMACEN", es un PDF de ~1.110 productos).
- [x] Ejemplo del PDF de entrega del proveedor: se importa automáticamente (recepción, 3.5).
- [ ] Remito en PDF de Baggio (el dueño va a preguntar si lo pueden mandar). Hoy la recepción de Baggio es a mano.
- [x] Al cliente se le vende en unidades enteras o en bultos; la unidad no se parte.
- [x] El mismo código de barras en dos proveedores son dos productos distintos (uno por proveedor). Se agrupan por código para comparar precios.

## 6. Stack
Igual que el ERP base: Java 21 + Spring Boot + JPA + PostgreSQL 16 + Flyway + JWT; React + TypeScript + Vite + Ant Design + Recharts. Puertos distintos a la panadería para poder correr los dos a la vez.

Sesión: el token dura 12 horas y el backend manda uno nuevo (header `X-Token-Renovado`) cuando le queda menos de la mitad, así que mientras se use no vence. Solo un token inválido o vencido da 401; si la base no responde un momento se contesta 503 y no se saca al usuario. El pedido que se está cargando se guarda en el navegador (borrador) y se recupera si se corta la sesión; se borra al guardar o al tocar Volver.
