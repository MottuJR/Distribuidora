package com.distribuidora.pedidos;

import com.distribuidora.AbstractIntegrationTest;
import com.distribuidora.listas.ExcelDePrueba;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Tomar, editar, entregar y cancelar pedidos sobre la lista de la semana, contra Postgres real. */
class PedidoIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper mapper = new ObjectMapper();
    private final String sufijo = UUID.randomUUID().toString().substring(0, 6);

    private String admin;
    private long proveedorId;
    private long clienteId;
    private long yerbaItem;   // costo 1000, bulto de 10
    private long aceiteItem;  // costo 2000, bulto de 12

    @BeforeEach
    void preparar() throws Exception {
        admin = login("admin@distribuidora.local", "changeme123");
        proveedorId = json(mockMvc.perform(post("/api/proveedores").header("Authorization", admin)
                .contentType("application/json").content("{\"nombre\":\"Prov " + sufijo + "\"}"))).get("id").asLong();
        importar(ExcelDePrueba.lista(
                new Object[]{"Y" + sufijo, "YERBA", "1 kg", 10, 1000},
                new Object[]{"A" + sufijo, "ACEITE", "900 cc", 12, 2000}));
        for (JsonNode item : json(mockMvc.perform(get("/api/semana").header("Authorization", admin)))) {
            if (item.get("codigoBarras").asText().equals("Y" + sufijo)) yerbaItem = item.get("itemId").asLong();
            if (item.get("codigoBarras").asText().equals("A" + sufijo)) aceiteItem = item.get("itemId").asLong();
        }
        clienteId = json(mockMvc.perform(post("/api/clientes").header("Authorization", admin)
                .contentType("application/json").content("{\"nombre\":\"Cliente " + sufijo + "\"}"))).get("id").asLong();
    }

    @Test
    void tomarUnPedidoEnBultosYUnidadesCongelaElPrecio() throws Exception {
        // margen general 0 (default en los tests): precio de venta = costo
        JsonNode pedido = crear(admin, "{\"itemListaId\":%d,\"bultos\":1,\"unidades\":5},{\"itemListaId\":%d,\"bultos\":0,\"unidades\":3}"
                .formatted(yerbaItem, aceiteItem));

        assertThat(pedido.get("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(pedido.get("total").decimalValue()).isEqualByComparingTo("21000"); // 15 * 1000 + 3 * 2000
        JsonNode yerba = linea(pedido, yerbaItem);
        assertThat(yerba.get("cantidadTotal").asInt()).isEqualTo(15);
        assertThat(yerba.get("precioUnitario").decimalValue()).isEqualByComparingTo("1000");

        // Sube el margen: el pedido ya tomado no cambia de precio, aunque se edite la cantidad.
        mockMvc.perform(put("/api/configuracion").header("Authorization", admin).contentType("application/json")
                .content("{\"margenGeneral\":50}")).andExpect(status().isOk());
        try {
            JsonNode editado = json(mockMvc.perform(put("/api/pedidos/" + pedido.get("id").asLong())
                    .header("Authorization", admin).contentType("application/json")
                    .content(body(clienteId, "{\"itemListaId\":%d,\"bultos\":2,\"unidades\":0}".formatted(yerbaItem))))
                    .andExpect(status().isOk()));
            assertThat(editado.get("items")).hasSize(1);
            assertThat(editado.get("total").decimalValue()).isEqualByComparingTo("20000");
        } finally {
            mockMvc.perform(put("/api/configuracion").header("Authorization", admin).contentType("application/json")
                    .content("{\"margenGeneral\":0}")).andExpect(status().isOk());
        }
    }

    @Test
    void conLaListaRetiradaSePuedeAjustarLoTomadoPeroNoAgregarProductosDeEsaLista() throws Exception {
        JsonNode pedido = crear(admin, "{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0}".formatted(yerbaItem));
        // Se retira la lista de este proveedor (pasó la semana).
        for (JsonNode l : json(mockMvc.perform(get("/api/listas").header("Authorization", admin)))) {
            if (l.get("proveedorId").asLong() == proveedorId && l.get("estado").asText().equals("VIGENTE")) {
                mockMvc.perform(post("/api/listas/" + l.get("id").asLong() + "/retirar").header("Authorization", admin))
                        .andExpect(status().isOk());
            }
        }

        // Faltante: el proveedor entregó menos -> se baja la cantidad del pedido.
        mockMvc.perform(put("/api/pedidos/" + pedido.get("id").asLong()).header("Authorization", admin)
                        .contentType("application/json")
                        .content(body(clienteId, "{\"itemListaId\":%d,\"bultos\":0,\"unidades\":4}".formatted(yerbaItem))))
                .andExpect(status().isOk());
        // Pero no se puede sumar un producto de una lista que ya no se ofrece.
        mockMvc.perform(put("/api/pedidos/" + pedido.get("id").asLong()).header("Authorization", admin)
                        .contentType("application/json")
                        .content(body(clienteId, "{\"itemListaId\":%d,\"bultos\":0,\"unidades\":4},{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0}"
                                .formatted(yerbaItem, aceiteItem))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void elMargenEspecialDelClienteParaUnProveedorPisaAlNormal() throws Exception {
        // EMACOR: 2% en este proveedor, aunque el producto tenga margen propio.
        mockMvc.perform(put("/api/clientes/" + clienteId + "/margenes").header("Authorization", admin)
                        .contentType("application/json")
                        .content("[{\"proveedorId\":%d,\"margenPorcentaje\":2}]".formatted(proveedorId)))
                .andExpect(status().isOk());
        JsonNode margenes = json(mockMvc.perform(get("/api/clientes/" + clienteId + "/margenes").header("Authorization", admin)));
        assertThat(margenes).hasSize(1);
        assertThat(margenes.get(0).get("proveedorNombre").asText()).isEqualTo("Prov " + sufijo);

        JsonNode yerbaCliente = null;
        for (JsonNode i : json(mockMvc.perform(get("/api/semana?clienteId=" + clienteId).header("Authorization", admin)))) {
            if (i.get("itemId").asLong() == yerbaItem) yerbaCliente = i;
        }
        assertThat(yerbaCliente.get("precioUnitario").decimalValue()).isEqualByComparingTo("1020");
        assertThat(yerbaCliente.get("origenMargen").asText()).isEqualTo("CLIENTE");

        JsonNode suyo = crear(admin, "{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0}".formatted(yerbaItem));
        assertThat(suyo.get("total").decimalValue()).isEqualByComparingTo("10200"); // 10 × 1000 × 1,02

        // Otro cliente sigue con el margen normal (0 en los tests).
        long otro = json(mockMvc.perform(post("/api/clientes").header("Authorization", admin)
                .contentType("application/json").content("{\"nombre\":\"Otro " + sufijo + "\"}"))).get("id").asLong();
        JsonNode delOtro = json(mockMvc.perform(post("/api/pedidos").header("Authorization", admin).contentType("application/json")
                .content(body(otro, "{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0}".formatted(yerbaItem))))
                .andExpect(status().isCreated()));
        assertThat(delOtro.get("total").decimalValue()).isEqualByComparingTo("10000");

        // Sin márgenes especiales vuelve al normal.
        mockMvc.perform(put("/api/clientes/" + clienteId + "/margenes").header("Authorization", admin)
                .contentType("application/json").content("[]")).andExpect(status().isOk());
        assertThat(json(mockMvc.perform(get("/api/clientes/" + clienteId + "/margenes").header("Authorization", admin)))).isEmpty();
    }

    @Test
    void elMargenEspecialPorCategoriaGanaSobreElDelProveedor() throws Exception {
        // EMACOR: 2% en todo el proveedor, pero la categoría "Sodas" (acá, el aceite) al 3%.
        long sodas = json(mockMvc.perform(post("/api/categorias").header("Authorization", admin).contentType("application/json")
                .content("{\"nombre\":\"Sodas %s\",\"margenPorcentaje\":50}".formatted(sufijo)))).get("id").asLong();
        jdbc.update("UPDATE productos SET categoria_id = ? WHERE codigo_barras = ?", sodas, "A" + sufijo);
        mockMvc.perform(put("/api/clientes/" + clienteId + "/margenes").header("Authorization", admin).contentType("application/json")
                        .content("[{\"proveedorId\":%d,\"margenPorcentaje\":2},{\"categoriaId\":%d,\"margenPorcentaje\":3}]"
                                .formatted(proveedorId, sodas)))
                .andExpect(status().isOk());
        JsonNode margenes = json(mockMvc.perform(get("/api/clientes/" + clienteId + "/margenes").header("Authorization", admin)));
        assertThat(margenes).hasSize(2);
        assertThat(margenes.get(1).get("categoriaNombre").asText()).isEqualTo("Sodas " + sufijo);

        JsonNode suyo = crear(admin, "{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0},{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0}".formatted(aceiteItem, yerbaItem));
        assertThat(suyo.get("total").decimalValue()).isEqualByComparingTo("34920"); // 12 × 2000 × 1,03 + 10 × 1000 × 1,02

        // Un margen tiene que ser de un proveedor o de una categoría, no de los dos ni de ninguno.
        mockMvc.perform(put("/api/clientes/" + clienteId + "/margenes").header("Authorization", admin).contentType("application/json")
                .content("[{\"proveedorId\":%d,\"categoriaId\":%d,\"margenPorcentaje\":3}]".formatted(proveedorId, sodas)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/clientes/" + clienteId + "/margenes").header("Authorization", admin).contentType("application/json")
                .content("[{\"margenPorcentaje\":3}]")).andExpect(status().isBadRequest());
    }

    @Test
    void loQueSeRompeEnElRepartoSeSacaDelPedidoYCuentaComoPerdida() throws Exception {
        JsonNode pedido = crear(admin, "{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0},{\"itemListaId\":%d,\"bultos\":0,\"unidades\":3}"
                .formatted(yerbaItem, aceiteItem));
        long id = pedido.get("id").asLong();
        BigDecimal antes = perdidasDeHoy();

        // 2 yerbas rotas: el pedido baja a 8 (8000 + 3 aceites 6000) y la pérdida es al costo (2 × 1000).
        JsonNode conRotura = json(mockMvc.perform(post("/api/pedidos/" + id + "/roturas").header("Authorization", admin)
                .contentType("application/json").content("{\"clave\":\"L%d\",\"unidades\":2,\"motivo\":\"Se cayó la caja\"}".formatted(yerbaItem)))
                .andExpect(status().isOk()));
        assertThat(conRotura.get("total").decimalValue()).isEqualByComparingTo("14000");
        assertThat(conRotura.get("roturas")).hasSize(1);
        assertThat(conRotura.get("roturas").get(0).get("costoTotal").decimalValue()).isEqualByComparingTo("2000");
        assertThat(perdidasDeHoy().subtract(antes)).isEqualByComparingTo("2000");

        // Los 3 aceites rotos: la línea se va. Más de lo que hay o sin motivo, no.
        mockMvc.perform(post("/api/pedidos/" + id + "/roturas").header("Authorization", admin).contentType("application/json")
                .content("{\"clave\":\"L%d\",\"unidades\":4,\"motivo\":\"x\"}".formatted(aceiteItem))).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/pedidos/" + id + "/roturas").header("Authorization", admin).contentType("application/json")
                .content("{\"clave\":\"L%d\",\"unidades\":1,\"motivo\":\" \"}".formatted(aceiteItem))).andExpect(status().isBadRequest());
        JsonNode sinAceite = json(mockMvc.perform(post("/api/pedidos/" + id + "/roturas").header("Authorization", admin)
                .contentType("application/json").content("{\"clave\":\"L%d\",\"unidades\":3,\"motivo\":\"Golpe\"}".formatted(aceiteItem)))
                .andExpect(status().isOk()));
        assertThat(sinAceite.get("items")).hasSize(1);

        // Deshacer: los aceites vuelven al pedido y dejan de ser pérdida.
        long roturaAceite = sinAceite.get("roturas").get(1).get("id").asLong();
        JsonNode deshecho = json(mockMvc.perform(post("/api/pedidos/roturas/" + roturaAceite + "/deshacer").header("Authorization", admin))
                .andExpect(status().isOk()));
        assertThat(deshecho.get("items")).hasSize(2);
        assertThat(deshecho.get("total").decimalValue()).isEqualByComparingTo("14000");
        assertThat(perdidasDeHoy().subtract(antes)).isEqualByComparingTo("2000");

        // Entregado ya no: va por nota de crédito.
        mockMvc.perform(post("/api/pedidos/" + id + "/entregar").header("Authorization", admin)).andExpect(status().isOk());
        mockMvc.perform(post("/api/pedidos/" + id + "/roturas").header("Authorization", admin).contentType("application/json")
                .content("{\"clave\":\"L%d\",\"unidades\":1,\"motivo\":\"x\"}".formatted(yerbaItem))).andExpect(status().isConflict());
    }

    @Test
    void laNotaDeCreditoBajaLaCuentaLoVendidoYDevuelveAlDeposito() throws Exception {
        JsonNode pedido = crear(admin, "{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0},{\"itemListaId\":%d,\"bultos\":0,\"unidades\":3}"
                .formatted(yerbaItem, aceiteItem));
        long id = pedido.get("id").asLong();
        String nc = "{\"clienteId\":%d,\"pedidoId\":%d,\"motivo\":\"DEVOLUCION\",\"items\":[%s]}";
        String yerba = "{\"clave\":\"L%d\",\"unidades\":%d,\"destino\":\"%s\"}";
        // Pendiente todavía no: eso va como rotura.
        mockMvc.perform(post("/api/notas-credito").header("Authorization", admin).contentType("application/json")
                .content(nc.formatted(clienteId, id, yerba.formatted(yerbaItem, 1, "DEPOSITO")))).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/pedidos/" + id + "/entregar").header("Authorization", admin)).andExpect(status().isOk());
        String hoy = java.time.LocalDate.now().toString();
        BigDecimal vendidoAntes = vendidoDeHoy(hoy);
        BigDecimal perdidasAntes = perdidasDeHoy();
        long productoYerba = jdbc.queryForObject("SELECT producto_id FROM items_lista WHERE id = ?", Long.class, yerbaItem);

        // 2 yerbas vuelven al depósito, 1 aceite se tira, más $500 de bonificación: 2000 + 2000 + 500.
        JsonNode nota = json(mockMvc.perform(post("/api/notas-credito").header("Authorization", admin).contentType("application/json")
                .content("{\"clienteId\":%d,\"pedidoId\":%d,\"motivo\":\"DEVOLUCION\",\"montoLibre\":500,\"items\":[%s,%s]}".formatted(
                        clienteId, id, yerba.formatted(yerbaItem, 2, "DEPOSITO"), yerba.formatted(aceiteItem, 1, "PERDIDA"))))
                .andExpect(status().isCreated()));
        assertThat(nota.get("total").decimalValue()).isEqualByComparingTo("4500");
        assertThat(stockDe(productoYerba)).isEqualTo(2);
        assertThat(vendidoAntes.subtract(vendidoDeHoy(hoy))).isEqualByComparingTo("4500");
        assertThat(perdidasDeHoy().subtract(perdidasAntes)).isEqualByComparingTo("2000");
        JsonNode cuenta = json(mockMvc.perform(get("/api/cuenta-corriente/" + clienteId).header("Authorization", admin)));
        assertThat(cuenta.get("saldo").get("saldo").decimalValue()).isEqualByComparingTo("11500");
        assertThat(cuenta.get("saldo").get("totalNotasCredito").decimalValue()).isEqualByComparingTo("4500");

        // No se puede devolver más de lo vendido (quedan 8 yerbas).
        JsonNode lineas = json(mockMvc.perform(get("/api/notas-credito/pedido/" + id).header("Authorization", admin)));
        for (JsonNode l : lineas) {
            if (l.get("clave").asText().equals("L" + yerbaItem)) assertThat(l.get("disponibles").asInt()).isEqualTo(8);
        }
        mockMvc.perform(post("/api/notas-credito").header("Authorization", admin).contentType("application/json")
                .content(nc.formatted(clienteId, id, yerba.formatted(yerbaItem, 9, "DEPOSITO")))).andExpect(status().isBadRequest());

        // Anular: la cuenta y lo vendido vuelven, y las yerbas salen del depósito.
        mockMvc.perform(post("/api/notas-credito/" + nota.get("id").asLong() + "/anular").header("Authorization", admin)
                .contentType("application/json").content("{\"motivo\":\"Me equivoqué\"}")).andExpect(status().isOk());
        assertThat(stockDe(productoYerba)).isZero();
        assertThat(vendidoDeHoy(hoy)).isEqualByComparingTo(vendidoAntes);
        assertThat(perdidasDeHoy()).isEqualByComparingTo(perdidasAntes);
        cuenta = json(mockMvc.perform(get("/api/cuenta-corriente/" + clienteId).header("Authorization", admin)));
        assertThat(cuenta.get("saldo").get("saldo").decimalValue()).isEqualByComparingTo("16000");
        assertThat(cuenta.get("movimientos").get(0).get("anulado").asBoolean()).isTrue();
    }

    private BigDecimal vendidoDeHoy(String hoy) throws Exception {
        return json(mockMvc.perform(get("/api/reportes?desde=%s&hasta=%s".formatted(hoy, hoy)).header("Authorization", admin)))
                .get("totales").get("vendido").decimalValue();
    }

    private int stockDe(long productoId) {
        return jdbc.queryForList("SELECT cantidad FROM stock WHERE producto_id = ?", Integer.class, productoId).stream()
                .findFirst().orElse(0);
    }

    @Test
    void seVeQuienPidioCadaBulto() throws Exception {
        crear(admin, "{\"itemListaId\":%d,\"bultos\":0,\"unidades\":5}".formatted(yerbaItem));
        crear(admin, "{\"itemListaId\":%d,\"bultos\":6,\"unidades\":0}".formatted(yerbaItem));

        JsonNode yerba = null;
        for (JsonNode b : json(mockMvc.perform(get("/api/pedidos/bultos").header("Authorization", admin)))) {
            if (b.get("itemListaId").asLong() == yerbaItem) yerba = b;
        }
        assertThat(yerba).isNotNull();
        assertThat(yerba.get("quienes")).hasSize(2);
        assertThat(yerba.get("quienes").get(0).get("clienteNombre").asText()).isEqualTo("Cliente " + sufijo);
        assertThat(yerba.get("quienes").get(1).get("bultos").asInt()).isEqualTo(6);
    }

    @Test
    void elDuenoLePonePrecioPropioODescuentoAUnaLineaSoloEnEsePedido() throws Exception {
        String vendedor = crearUsuario("vp", "VENDEDOR");
        long id = crear(vendedor, "{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0},{\"itemListaId\":%d,\"bultos\":0,\"unidades\":2}"
                .formatted(yerbaItem, aceiteItem)).get("id").asLong(); // 10 × 1000 + 2 × 2000

        // El dueño: yerba a $900 y 10% en el aceite (1800).
        String especial = "{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0,\"precioUnitario\":900},"
                + "{\"itemListaId\":%d,\"bultos\":0,\"unidades\":2,\"descuentoPorcentaje\":10}";
        JsonNode editado = json(mockMvc.perform(put("/api/pedidos/" + id).header("Authorization", admin).contentType("application/json")
                .content(body(clienteId, especial.formatted(yerbaItem, aceiteItem)))).andExpect(status().isOk()));
        assertThat(editado.get("total").decimalValue()).isEqualByComparingTo("12600");
        JsonNode yerba = linea(editado, yerbaItem);
        assertThat(yerba.get("precioLista").decimalValue()).isEqualByComparingTo("1000");
        assertThat(yerba.get("precioManual").decimalValue()).isEqualByComparingTo("900");
        assertThat(linea(editado, aceiteItem).get("precioUnitario").decimalValue()).isEqualByComparingTo("1800");

        // El vendedor cambia cantidades: los precios del dueño quedan; si manda precio o descuento, no cuenta.
        String delVendedor = "{\"itemListaId\":%d,\"bultos\":2,\"unidades\":0,\"precioUnitario\":1},"
                + "{\"itemListaId\":%d,\"bultos\":0,\"unidades\":2,\"descuentoPorcentaje\":50}";
        JsonNode cambiado = json(mockMvc.perform(put("/api/pedidos/" + id).header("Authorization", vendedor).contentType("application/json")
                .content(body(clienteId, delVendedor.formatted(yerbaItem, aceiteItem)))).andExpect(status().isOk()));
        assertThat(cambiado.get("total").decimalValue()).isEqualByComparingTo("21600"); // 20 × 900 + 2 × 1800

        // El dueño vuelve la yerba al precio de lista (sin precio propio) y saca el descuento.
        String sinEspecial = "{\"itemListaId\":%d,\"bultos\":2,\"unidades\":0},{\"itemListaId\":%d,\"bultos\":0,\"unidades\":2}";
        JsonNode normal = json(mockMvc.perform(put("/api/pedidos/" + id).header("Authorization", admin).contentType("application/json")
                .content(body(clienteId, sinEspecial.formatted(yerbaItem, aceiteItem)))).andExpect(status().isOk()));
        assertThat(normal.get("total").decimalValue()).isEqualByComparingTo("24000");
        assertThat(linea(normal, yerbaItem).get("precioManual").isNull()).isTrue();

        // Descuento de 100% o precio 0, no.
        mockMvc.perform(put("/api/pedidos/" + id).header("Authorization", admin).contentType("application/json")
                .content(body(clienteId, "{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0,\"descuentoPorcentaje\":100}".formatted(yerbaItem))))
                .andExpect(status().isBadRequest());
    }

    private BigDecimal perdidasDeHoy() throws Exception {
        String hoy = java.time.LocalDate.now().toString();
        JsonNode reporte = json(mockMvc.perform(get("/api/reportes?desde=%s&hasta=%s".formatted(hoy, hoy)).header("Authorization", admin)));
        for (JsonNode g : reporte.get("gastosPorCategoria")) {
            if (g.get("nombre").asText().equals("Pérdidas de mercadería")) return g.get("vendido").decimalValue();
        }
        return BigDecimal.ZERO;
    }

    @Test
    void recalcularPreciosAplicaElMargenEspecialAUnPedidoYaTomado() throws Exception {
        JsonNode pedido = crear(admin, "{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0}".formatted(yerbaItem));
        assertThat(pedido.get("total").decimalValue()).isEqualByComparingTo("10000");
        // Después se le carga el 2% al cliente: el pedido no cambia solo...
        mockMvc.perform(put("/api/clientes/" + clienteId + "/margenes").header("Authorization", admin)
                        .contentType("application/json")
                        .content("[{\"proveedorId\":%d,\"margenPorcentaje\":2}]".formatted(proveedorId)))
                .andExpect(status().isOk());
        long id = pedido.get("id").asLong();
        assertThat(json(mockMvc.perform(get("/api/pedidos/" + id).header("Authorization", admin))).get("total").decimalValue())
                .isEqualByComparingTo("10000");
        // Ver los precios de hoy no guarda nada.
        JsonNode precios = json(mockMvc.perform(get("/api/pedidos/" + id + "/precios-actuales").header("Authorization", admin))
                .andExpect(status().isOk()));
        assertThat(precios.get(0).get("clave").asText()).isEqualTo("L" + yerbaItem);
        assertThat(precios.get(0).get("precioUnitario").decimalValue()).isEqualByComparingTo("1020");
        assertThat(json(mockMvc.perform(get("/api/pedidos/" + id).header("Authorization", admin))).get("total").decimalValue())
                .isEqualByComparingTo("10000");
        // Guardar sin pedir el recálculo tampoco cambia los precios...
        String items = "{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0}".formatted(yerbaItem);
        mockMvc.perform(put("/api/pedidos/" + id).header("Authorization", admin).contentType("application/json")
                .content(body(clienteId, items))).andExpect(status().isOk());
        assertThat(json(mockMvc.perform(get("/api/pedidos/" + id).header("Authorization", admin))).get("total").decimalValue())
                .isEqualByComparingTo("10000");
        // ...recién al guardar con recalcularPrecios.
        String conRecalculo = "{\"clienteId\":%d,\"items\":[%s],\"recalcularPrecios\":true}".formatted(clienteId, items);
        JsonNode recalculado = json(mockMvc.perform(put("/api/pedidos/" + id).header("Authorization", admin)
                .contentType("application/json").content(conRecalculo)).andExpect(status().isOk()));
        assertThat(recalculado.get("total").decimalValue()).isEqualByComparingTo("10200");
        assertThat(linea(recalculado, yerbaItem).get("precioUnitario").decimalValue()).isEqualByComparingTo("1020");
    }

    @Test
    void elConsolidadoDeLaSemanaSumaLosPedidosYMuestraElBultoAbierto() throws Exception {
        // aceite: bulto de 12. Un cliente pide 6, otro 7 → 13 u. = 1 bulto + 1 suelta, faltan 11.
        crear(admin, "{\"itemListaId\":%d,\"bultos\":0,\"unidades\":6}".formatted(aceiteItem));
        crear(admin, "{\"itemListaId\":%d,\"bultos\":0,\"unidades\":7},{\"itemListaId\":%d,\"bultos\":2,\"unidades\":0}"
                .formatted(aceiteItem, yerbaItem));
        long cancelado = crear(admin, "{\"itemListaId\":%d,\"bultos\":5,\"unidades\":0}".formatted(aceiteItem)).get("id").asLong();
        mockMvc.perform(post("/api/pedidos/" + cancelado + "/cancelar").header("Authorization", admin)).andExpect(status().isOk());

        JsonNode aceite = null;
        JsonNode yerba = null;
        for (JsonNode b : json(mockMvc.perform(get("/api/pedidos/bultos").header("Authorization", admin)).andExpect(status().isOk()))) {
            if (b.get("itemListaId").asLong() == aceiteItem) aceite = b;
            if (b.get("itemListaId").asLong() == yerbaItem) yerba = b;
        }
        assertThat(aceite).isNotNull();
        assertThat(aceite.get("unidadesPedidas").asLong()).isEqualTo(13); // el cancelado no cuenta
        assertThat(aceite.get("bultosCompletos").asLong()).isEqualTo(1);
        assertThat(aceite.get("unidadesSueltas").asLong()).isEqualTo(1);
        assertThat(aceite.get("faltanParaCerrar").asLong()).isEqualTo(11);
        assertThat(aceite.get("cantidadPedidos").asLong()).isEqualTo(2);
        assertThat(yerba.get("faltanParaCerrar").asLong()).isZero(); // 2 bultos justos
    }

    @Test
    void validaCantidadesYProductosRepetidos() throws Exception {
        mockMvc.perform(post("/api/pedidos").header("Authorization", admin).contentType("application/json")
                        .content(body(clienteId, "{\"itemListaId\":%d,\"bultos\":0,\"unidades\":0}".formatted(yerbaItem))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/pedidos").header("Authorization", admin).contentType("application/json")
                        .content(body(clienteId, "{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0},{\"itemListaId\":%d,\"bultos\":0,\"unidades\":2}"
                                .formatted(yerbaItem, yerbaItem))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/pedidos").header("Authorization", admin).contentType("application/json")
                        .content(body(clienteId, "")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cadaVendedorVeSoloSusPedidosYUnPedidoEntregadoNoSeEdita() throws Exception {
        String v1 = crearUsuario("v1", "VENDEDOR");
        String v2 = crearUsuario("v2", "VENDEDOR");
        JsonNode pedido = crear(v1, "{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0}".formatted(aceiteItem));
        long id = pedido.get("id").asLong();

        assertThat(json(mockMvc.perform(get("/api/pedidos").header("Authorization", v2))).findValues("id")
                .stream().map(JsonNode::asLong)).doesNotContain(id);
        mockMvc.perform(get("/api/pedidos/" + id).header("Authorization", v2)).andExpect(status().isForbidden());
        JsonNode delDueno = json(mockMvc.perform(get("/api/pedidos?clienteId=" + clienteId).header("Authorization", admin)));
        assertThat(delDueno).hasSize(1);
        // El dueño ve el costo al proveedor; el vendedor no.
        assertThat(delDueno.get(0).get("costoTotal").isNumber()).isTrue();
        assertThat(json(mockMvc.perform(get("/api/pedidos").header("Authorization", v1))).get(0).get("costoTotal").isNull())
                .isTrue();

        mockMvc.perform(post("/api/pedidos/" + id + "/entregar").header("Authorization", v1)).andExpect(status().isOk());
        mockMvc.perform(put("/api/pedidos/" + id).header("Authorization", v1).contentType("application/json")
                        .content(body(clienteId, "{\"itemListaId\":%d,\"bultos\":2,\"unidades\":0}".formatted(aceiteItem))))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/pedidos/" + id + "/cancelar").header("Authorization", v1)).andExpect(status().isConflict());
    }

    private JsonNode crear(String token, String items) throws Exception {
        return json(mockMvc.perform(post("/api/pedidos").header("Authorization", token).contentType("application/json")
                .content(body(clienteId, items))).andExpect(status().isCreated()));
    }

    private static String body(long clienteId, String items) {
        return "{\"clienteId\":%d,\"items\":[%s]}".formatted(clienteId, items);
    }

    private static JsonNode linea(JsonNode pedido, long itemListaId) {
        for (JsonNode i : pedido.get("items")) {
            if (i.get("itemListaId").asLong() == itemListaId) return i;
        }
        throw new AssertionError("No está la línea " + itemListaId);
    }

    private void importar(byte[] excel) throws Exception {
        mockMvc.perform(multipart("/api/listas").file(new MockMultipartFile("archivo", "l.xlsx", null, excel))
                .param("proveedorId", String.valueOf(proveedorId)).header("Authorization", admin))
                .andExpect(status().isOk());
    }

    private String crearUsuario(String prefijo, String rol) throws Exception {
        String email = prefijo + "-" + sufijo + "@distribuidora.local";
        mockMvc.perform(post("/api/usuarios").header("Authorization", admin).contentType("application/json")
                        .content("{\"nombre\":\"%s\",\"email\":\"%s\",\"password\":\"clave1234\",\"rol\":\"%s\"}"
                                .formatted(prefijo, email, rol)))
                .andExpect(status().isCreated());
        return login(email, "clave1234");
    }

    private String login(String email, String password) throws Exception {
        return "Bearer " + json(mockMvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))).get("token").asText();
    }

    private JsonNode json(ResultActions acciones) throws Exception {
        return mapper.readTree(acciones.andReturn().getResponse().getContentAsString());
    }
}
