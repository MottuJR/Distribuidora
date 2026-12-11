package com.distribuidora.compras;

import com.distribuidora.AbstractIntegrationTest;
import com.distribuidora.listas.ExcelDePrueba;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Cierre de la toma de pedidos, compra sugerida en bultos, ajuste, Excel con columna PEDIDO, reapertura y confirmación. */
class CompraIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper mapper = new ObjectMapper();
    private final String sufijo = UUID.randomUUID().toString().substring(0, 6);
    private final String codigoA = "91" + Math.abs(sufijo.hashCode());
    private final String codigoB = "92" + Math.abs(sufijo.hashCode());

    private String admin;
    private long listaId;
    private long proveedorId;
    private long itemA;      // bulto de 12
    private long itemB;      // bulto de 10
    private long clienteId;
    private long pedido1;    // 6 de A + 3 de B
    private long pedido2;    // 7 de A

    @BeforeEach
    void preparar() throws Exception {
        admin = login("admin@distribuidora.local", "changeme123");
        proveedorId = json(mockMvc.perform(post("/api/proveedores").header("Authorization", admin)
                .contentType("application/json").content("{\"nombre\":\"Mayorista " + sufijo + "\"}"))).get("id").asLong();
        Map<String, Object[][]> hojas = new LinkedHashMap<>();
        hojas.put("ALMACEN", new Object[][]{{codigoA, "ACEITE " + sufijo, "1,5 L", 12, 100.0, "Si"}});
        hojas.put("BEBIDAS", new Object[][]{{codigoB, "GASEOSA " + sufijo, "2 L", 10, 50.0, "No"}});
        listaId = json(mockMvc.perform(multipart("/api/listas").file(new MockMultipartFile("archivo", "lista.xlsx", null,
                        ExcelDePrueba.formatoMayorista(hojas)))
                .param("proveedorId", String.valueOf(proveedorId)).header("Authorization", admin))
                .andExpect(status().isOk())).get("lista").get("id").asLong();
        for (JsonNode i : json(mockMvc.perform(get("/api/listas/" + listaId + "/items").header("Authorization", admin)))) {
            if (i.get("codigoBarras").asText().equals(codigoA)) itemA = i.get("itemId").asLong();
            if (i.get("codigoBarras").asText().equals(codigoB)) itemB = i.get("itemId").asLong();
        }
        clienteId = json(mockMvc.perform(post("/api/clientes").header("Authorization", admin).contentType("application/json")
                .content("{\"nombre\":\"Cliente " + sufijo + "\"}"))).get("id").asLong();
        pedido1 = pedido("{\"itemListaId\":%d,\"bultos\":0,\"unidades\":6},{\"itemListaId\":%d,\"bultos\":0,\"unidades\":3}"
                .formatted(itemA, itemB));
        pedido2 = pedido("{\"itemListaId\":%d,\"bultos\":0,\"unidades\":7}".formatted(itemA));
    }

    @Test
    void cerrarArmaLaCompraSugeridaYBloqueaAgregarProductos() throws Exception {
        JsonNode compra = cerrar();
        assertThat(compra.get("estado").asText()).isEqualTo("BORRADOR");
        JsonNode a = item(compra, itemA);
        assertThat(a.get("unidadesPedidas").asLong()).isEqualTo(13);
        assertThat(a.get("bultosSugeridos").asLong()).isEqualTo(2);
        assertThat(a.get("bultos").asInt()).isEqualTo(2);
        assertThat(a.get("diferencia").asLong()).isEqualTo(11); // sobran 11
        assertThat(a.get("pedidos")).hasSize(2);
        assertThat(item(compra, itemB).get("bultos").asInt()).isEqualTo(1);

        // Cerrada: no se agregan productos de esa lista, ni se sube lo pedido; bajar sí.
        mockMvc.perform(post("/api/pedidos").header("Authorization", admin).contentType("application/json")
                        .content(cuerpo("{\"itemListaId\":%d,\"bultos\":0,\"unidades\":1}".formatted(itemA))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/pedidos/" + pedido2).header("Authorization", admin).contentType("application/json")
                        .content(cuerpo("{\"itemListaId\":%d,\"bultos\":0,\"unidades\":8}".formatted(itemA))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/pedidos/" + pedido2).header("Authorization", admin).contentType("application/json")
                        .content(cuerpo("{\"itemListaId\":%d,\"bultos\":0,\"unidades\":6}".formatted(itemA))))
                .andExpect(status().isOk());

        // Lo pedido se recalcula (12 = 1 bulto justo), los bultos guardados no cambian solos.
        a = item(detalle(compra), itemA);
        assertThat(a.get("unidadesPedidas").asLong()).isEqualTo(12);
        assertThat(a.get("bultosSugeridos").asLong()).isEqualTo(1);
        assertThat(a.get("bultos").asInt()).isEqualTo(2);
    }

    @Test
    void ajustarBultosMuestraFaltantesYElExcelCompletaLaColumnaPedido() throws Exception {
        long compraId = cerrar().get("id").asLong();
        JsonNode compra = json(mockMvc.perform(put("/api/compras/" + compraId + "/bultos").header("Authorization", admin)
                .contentType("application/json")
                .content("{\"items\":[{\"itemListaId\":%d,\"bultos\":1},{\"itemListaId\":%d,\"bultos\":0}]}".formatted(itemA, itemB)))
                .andExpect(status().isOk()));
        assertThat(item(compra, itemA).get("diferencia").asLong()).isEqualTo(-1); // 12 comprados, 13 pedidos
        assertThat(item(compra, itemB).get("diferencia").asLong()).isEqualTo(-3);
        assertThat(compra.get("unidadesFaltantes").asLong()).isEqualTo(4);
        assertThat(compra.get("tieneExcelOriginal").asBoolean()).isTrue();

        byte[] excel = mockMvc.perform(get("/api/compras/" + compraId + "/excel").header("Authorization", admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        Map<String, String> pedidoPorCodigo = new HashMap<>();
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(excel))) {
            DataFormatter f = new DataFormatter();
            assertThat(wb.getNumberOfSheets()).isEqualTo(2); // es el archivo original, con sus hojas
            for (Sheet hoja : wb) {
                for (Row r : hoja) {
                    if (r.getRowNum() > 0) {
                        pedidoPorCodigo.put(f.formatCellValue(r.getCell(7)), f.formatCellValue(r.getCell(8)));
                    }
                }
            }
        }
        assertThat(pedidoPorCodigo.get(codigoA)).isEqualTo("1");
        assertThat(pedidoPorCodigo.get(codigoB)).isEmpty(); // 0 bultos: no se pide
    }

    @Test
    void reabrirDescartaLaCompraYConfirmarLaCongela() throws Exception {
        long compraId = cerrar().get("id").asLong();
        mockMvc.perform(delete("/api/compras/" + compraId).header("Authorization", admin)).andExpect(status().isNoContent());
        pedido("{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0}".formatted(itemA)); // abierta de nuevo

        long otra = cerrar().get("id").asLong();
        assertThat(item(detalle(otra), itemA).get("unidadesPedidas").asLong()).isEqualTo(25);
        mockMvc.perform(post("/api/compras/" + otra + "/confirmar").header("Authorization", admin)).andExpect(status().isOk());
        mockMvc.perform(put("/api/compras/" + otra + "/bultos").header("Authorization", admin).contentType("application/json")
                .content("{\"items\":[{\"itemListaId\":%d,\"bultos\":5}]}".formatted(itemA))).andExpect(status().isConflict());
        mockMvc.perform(delete("/api/compras/" + otra).header("Authorization", admin)).andExpect(status().isConflict());
        mockMvc.perform(post("/api/compras/cerrar/" + listaId).header("Authorization", admin)).andExpect(status().isConflict());
    }

    @Test
    void elVendedorNoArmaCompras() throws Exception {
        String email = "v-compra-" + sufijo + "@distribuidora.local";
        mockMvc.perform(post("/api/usuarios").header("Authorization", admin).contentType("application/json")
                        .content("{\"nombre\":\"V\",\"email\":\"%s\",\"password\":\"clave1234\",\"rol\":\"VENDEDOR\"}".formatted(email)))
                .andExpect(status().isCreated());
        String vendedor = login(email, "clave1234");
        mockMvc.perform(post("/api/compras/cerrar/" + listaId).header("Authorization", vendedor)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/compras/semana").header("Authorization", vendedor)).andExpect(status().isForbidden());
    }

    @Test
    void alRecibirElSobranteVaAlDepositoYSeVendeHastaAgotarlo() throws Exception {
        long compraId = cerrar().get("id").asLong(); // A: 2 bultos (24) para 13 pedidas; B: 1 bulto (10) para 3
        mockMvc.perform(post("/api/compras/" + compraId + "/confirmar").header("Authorization", admin)).andExpect(status().isOk());
        assertThat(json(mockMvc.perform(get("/api/stock").header("Authorization", admin))).findValues("codigoBarras").stream()
                .noneMatch(c -> c.asText().equals(codigoA))).isTrue(); // confirmar no mueve stock: entra al recibir
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/a-mano").header("Authorization", admin)).andExpect(status().isOk());
        assertThat(json(mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/cerrar").header("Authorization", admin))
                .andExpect(status().isOk())).get("estado").asText()).isEqualTo("RECIBIDA");

        JsonNode a = enStock(codigoA);
        assertThat(a.get("cantidad").asInt()).isEqualTo(11);
        assertThat(enStock(codigoB).get("cantidad").asInt()).isEqualTo(7);
        assertThat(a.get("costoUnitario").asDouble()).isEqualTo(100.0);
        long productoA = a.get("productoId").asLong();

        // Un pedido se lleva 5 del depósito; no se puede pedir más de lo que hay.
        String linea = "{\"productoStockId\":%d,\"bultos\":0,\"unidades\":%d}";
        long pedido = pedido(linea.formatted(productoA, 5));
        assertThat(enStock(codigoA).get("cantidad").asInt()).isEqualTo(6);
        mockMvc.perform(post("/api/pedidos").header("Authorization", admin).contentType("application/json")
                .content(cuerpo(linea.formatted(productoA, 7)))).andExpect(status().isBadRequest());

        // Editar devuelve o toma la diferencia; cancelar devuelve todo.
        mockMvc.perform(put("/api/pedidos/" + pedido).header("Authorization", admin).contentType("application/json")
                .content(cuerpo(linea.formatted(productoA, 2)))).andExpect(status().isOk());
        assertThat(enStock(codigoA).get("cantidad").asInt()).isEqualTo(9);
        mockMvc.perform(post("/api/pedidos/" + pedido + "/cancelar").header("Authorization", admin)).andExpect(status().isOk());
        assertThat(enStock(codigoA).get("cantidad").asInt()).isEqualTo(11);

        // Ajuste a mano (rotura) y su historial.
        mockMvc.perform(post("/api/stock/" + productoA + "/ajuste").header("Authorization", admin).contentType("application/json")
                .content("{\"cantidad\":-1,\"tipo\":\"PERDIDA\",\"motivo\":\"Se rompió una\"}")).andExpect(status().isOk());
        JsonNode movimientos = json(mockMvc.perform(get("/api/stock/" + productoA + "/movimientos").header("Authorization", admin)));
        assertThat(movimientos.get(0).get("saldo").asInt()).isEqualTo(10);
        assertThat(movimientos).hasSize(5); // compra, pedido, edición, cancelación, ajuste

        // Las líneas del depósito no cuentan para la compra al proveedor.
        assertThat(item(detalle(compraId), itemA).get("unidadesPedidas").asLong()).isEqualTo(13);
    }

    @Test
    void laRecepcionCerradaSeReabreParaCorregirYElStockSeRecalcula() throws Exception {
        long compraId = cerrar().get("id").asLong(); // A: 24 para 13 pedidas; B: 10 para 3
        mockMvc.perform(post("/api/compras/" + compraId + "/confirmar").header("Authorization", admin)).andExpect(status().isOk());
        String reabrir = "/api/compras/" + compraId + "/recepcion/reabrir";
        mockMvc.perform(post(reabrir).header("Authorization", admin)).andExpect(status().isConflict()); // no está cerrada
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/a-mano").header("Authorization", admin)).andExpect(status().isOk());
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/cerrar").header("Authorization", admin)).andExpect(status().isOk());
        assertThat(enStock(codigoB).get("cantidad").asInt()).isEqualTo(7);

        // Se tipeó mal: de B llegaron 8, no 10. Reabrir saca lo que entró y deja lo cargado.
        JsonNode compra = json(mockMvc.perform(post(reabrir).header("Authorization", admin)).andExpect(status().isOk()));
        assertThat(compra.get("estado").asText()).isEqualTo("CONFIRMADA");
        assertThat(item(compra, itemB).get("unidadesRecibidas").asInt()).isEqualTo(10);
        mockMvc.perform(put("/api/compras/" + compraId + "/recepcion").header("Authorization", admin).contentType("application/json")
                .content("{\"items\":[{\"itemListaId\":%d,\"unidadesRecibidas\":8}]}".formatted(itemB))).andExpect(status().isOk());
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/cerrar").header("Authorization", admin)).andExpect(status().isOk());
        assertThat(enStock(codigoA).get("cantidad").asInt()).isEqualTo(11);
        assertThat(enStock(codigoB).get("cantidad").asInt()).isEqualTo(5);

        // Si ya se vendió parte de lo que entró, no se reabre.
        long productoA = enStock(codigoA).get("productoId").asLong();
        pedido("{\"productoStockId\":%d,\"bultos\":0,\"unidades\":5}".formatted(productoA));
        mockMvc.perform(post(reabrir).header("Authorization", admin)).andExpect(status().isBadRequest());
        assertThat(detalle(compraId).get("estado").asText()).isEqualTo("RECIBIDA");
        assertThat(enStock(codigoB).get("cantidad").asInt()).isEqualTo(5);
        // Con un pedido de la compra ya entregado tampoco (aunque el stock esté).
        mockMvc.perform(post("/api/pedidos/" + pedido1 + "/entregar").header("Authorization", admin)).andExpect(status().isOk());
        String error = mockMvc.perform(post(reabrir).header("Authorization", admin)).andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(error).contains("ya se entregaron pedidos").contains("N° " + pedido1);
    }

    @Test
    void loQueSeLeSacaAUnPedidoDespuesDeRecibirVuelveAlDeposito() throws Exception {
        long compraId = cerrar().get("id").asLong(); // A: 24 para 13 pedidas; B: 10 para 3
        mockMvc.perform(post("/api/compras/" + compraId + "/confirmar").header("Authorization", admin)).andExpect(status().isOk());
        // Antes de recibir, bajar un pedido no toca el stock: en la recepción va a sobrar más.
        mockMvc.perform(put("/api/pedidos/" + pedido2).header("Authorization", admin).contentType("application/json")
                .content(cuerpo("{\"itemListaId\":%d,\"bultos\":0,\"unidades\":6}".formatted(itemA)))).andExpect(status().isOk());
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/a-mano").header("Authorization", admin)).andExpect(status().isOk());
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/cerrar").header("Authorization", admin)).andExpect(status().isOk());
        assertThat(enStock(codigoA).get("cantidad").asInt()).isEqualTo(12); // 24 - 6 - 6
        assertThat(enStock(codigoB).get("cantidad").asInt()).isEqualTo(7);

        // Ya llegó: bajar A de 6 a 2 y sacar B del pedido 1 los manda al depósito.
        mockMvc.perform(put("/api/pedidos/" + pedido1).header("Authorization", admin).contentType("application/json")
                .content(cuerpo("{\"itemListaId\":%d,\"bultos\":0,\"unidades\":2}".formatted(itemA)))).andExpect(status().isOk());
        assertThat(enStock(codigoA).get("cantidad").asInt()).isEqualTo(16);
        assertThat(enStock(codigoB).get("cantidad").asInt()).isEqualTo(10);
        // Cancelar el pedido 2 devuelve sus 6.
        mockMvc.perform(post("/api/pedidos/" + pedido2 + "/cancelar").header("Authorization", admin)).andExpect(status().isOk());
        assertThat(enStock(codigoA).get("cantidad").asInt()).isEqualTo(22);
        JsonNode movimientos = json(mockMvc.perform(get("/api/stock/" + enStock(codigoA).get("productoId").asLong() + "/movimientos")
                .header("Authorization", admin)));
        assertThat(movimientos.get(0).get("motivo").asText()).contains("ya había llegado");
    }

    @Test
    void laRecepcionConRemitoSacaFaltantesDeLosPedidosYDecideLoQueVinoDeMas() throws Exception {
        long compraId = cerrar().get("id").asLong(); // A: 2 bultos (24) para 13 pedidas; B: 1 bulto (10) para 3
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/a-mano").header("Authorization", admin))
                .andExpect(status().isConflict()); // sin confirmar
        mockMvc.perform(post("/api/compras/" + compraId + "/confirmar").header("Authorization", admin)).andExpect(status().isOk());

        // Empezar a mano y volver atrás: queda como antes de empezar la recepción.
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/a-mano").header("Authorization", admin)).andExpect(status().isOk());
        JsonNode deshecha = json(mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/deshacer").header("Authorization", admin))
                .andExpect(status().isOk()));
        assertThat(deshecha.get("recepcionIniciada").asBoolean()).isFalse();

        // El mayorista trajo 1 bulto de A (a otro precio), 2 de B y algo que no está en la lista.
        byte[] pdf = RemitoDePrueba.pdf("Presupuesto N\u00ba 30.248", "Fecha: 01/12/2026",
                "0000" + codigoA + " - ACEITE " + sufijo + " 12,00 1 110,00 1.320,00",
                codigoB + " - GASEOSA " + sufijo + " 10,00 2 55,00 1.100,00",
                "7790000000999 - OTRA COSA 6,00 1 10,00 60,00", "Importe total: 2.480,00");
        JsonNode compra = json(mockMvc.perform(multipart("/api/compras/" + compraId + "/recepcion/remito")
                .file(new MockMultipartFile("archivo", "remito.pdf", "application/pdf", pdf)).header("Authorization", admin))
                .andExpect(status().isOk()));
        assertThat(compra.get("remitoNumero").asText()).isEqualTo("30.248");
        assertThat(compra.get("remitoTotal").decimalValue()).isEqualByComparingTo("2480");
        assertThat(compra.get("sinProducto")).hasSize(1);
        assertThat(compra.get("pendientes").asLong()).isEqualTo(2);
        JsonNode a = item(compra, itemA);
        assertThat(a.get("unidadesRecibidas").asInt()).isEqualTo(12);
        assertThat(a.get("costoRemito").decimalValue()).isEqualByComparingTo("110");
        assertThat(a.get("faltaParaClientes").asLong()).isEqualTo(1);
        assertThat(item(compra, itemB).get("extra").asLong()).isEqualTo(10);
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/cerrar").header("Authorization", admin))
                .andExpect(status().isBadRequest());

        // El dueño elige a quién sacarle lo que no vino; se puede deshacer.
        String faltante = "{\"pedidoId\":%d,\"itemListaId\":%d,\"unidades\":1}".formatted(pedido2, itemA);
        compra = json(mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/faltantes").header("Authorization", admin)
                .contentType("application/json").content(faltante)).andExpect(status().isOk()));
        assertThat(item(compra, itemA).get("faltaParaClientes").asLong()).isZero();
        long faltanteId = compra.get("faltantes").get(0).get("id").asLong();
        compra = json(mockMvc.perform(delete("/api/compras/" + compraId + "/recepcion/faltantes/" + faltanteId)
                .header("Authorization", admin)).andExpect(status().isOk()));
        assertThat(item(compra, itemA).get("faltaParaClientes").asLong()).isEqualTo(1);
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/faltantes").header("Authorization", admin)
                .contentType("application/json").content(faltante)).andExpect(status().isOk());
        JsonNode p2 = json(mockMvc.perform(get("/api/pedidos/" + pedido2).header("Authorization", admin)));
        assertThat(p2.get("faltantes")).hasSize(1);
        // Con faltantes sacados a pedidos no se puede volver atrás.
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/deshacer").header("Authorization", admin))
                .andExpect(status().isBadRequest());
        assertThat(p2.get("faltantes").get(0).get("unidades").asInt()).isEqualTo(1);
        assertThat(p2.get("items").get(0).get("cantidadTotal").asInt()).isEqualTo(6);

        // Lo que vino de más de B se devuelve; queda en el depósito lo que sobra de lo comprado.
        compra = json(mockMvc.perform(put("/api/compras/" + compraId + "/recepcion").header("Authorization", admin)
                .contentType("application/json")
                .content("{\"items\":[{\"itemListaId\":%d,\"unidadesRecibidas\":20,\"destinoExtra\":\"DEVUELTO\"}]}".formatted(itemB)))
                .andExpect(status().isOk()));
        assertThat(compra.get("pendientes").asLong()).isZero();
        assertThat(compra.get("totalRecibido").decimalValue()).isEqualByComparingTo("1870"); // 12 x 110 + 10 x 55
        compra = json(mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/cerrar").header("Authorization", admin))
                .andExpect(status().isOk()));
        assertThat(compra.get("estado").asText()).isEqualTo("RECIBIDA");
        JsonNode b = enStock(codigoB);
        assertThat(b.get("cantidad").asInt()).isEqualTo(7);
        assertThat(b.get("costoUnitario").decimalValue()).isEqualByComparingTo("55");
        mockMvc.perform(get("/api/compras/" + compraId + "/remito").header("Authorization", admin)).andExpect(status().isOk());
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/a-mano").header("Authorization", admin))
                .andExpect(status().isConflict());
    }

    @Test
    void aUnProveedorQueVendePorUnidadSeLeCompraLoJustoYLaPlanillaLlevaBultosYUnidades() throws Exception {
        mockMvc.perform(put("/api/proveedores/" + proveedorId).header("Authorization", admin).contentType("application/json")
                .content("{\"nombre\":\"Mayorista %s\",\"vendeSuelto\":true}".formatted(sufijo))).andExpect(status().isOk());
        JsonNode compra = cerrar(); // A: 13 pedidas (bulto de 12) → 1 b. + 1 u.; B: 3 (bulto de 10) → 3 u.
        assertThat(compra.get("vendeSuelto").asBoolean()).isTrue();
        JsonNode a = item(compra, itemA);
        assertThat(a.get("bultos").asInt()).isEqualTo(1);
        assertThat(a.get("unidadesSueltas").asInt()).isEqualTo(1);
        assertThat(a.get("diferencia").asLong()).isZero();
        assertThat(item(compra, itemB).get("unidadesCompradas").asLong()).isEqualTo(3);

        // B: medio bulto.
        compra = json(mockMvc.perform(put("/api/compras/" + compra.get("id").asLong() + "/bultos").header("Authorization", admin)
                .contentType("application/json")
                .content("{\"items\":[{\"itemListaId\":%d,\"bultos\":0,\"unidades\":5}]}".formatted(itemB))).andExpect(status().isOk()));
        assertThat(item(compra, itemB).get("diferencia").asLong()).isEqualTo(2);

        byte[] excel = mockMvc.perform(get("/api/compras/" + compra.get("id").asLong() + "/excel").header("Authorization", admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        Map<String, String> unidadesPorCodigo = new HashMap<>();
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(excel))) {
            DataFormatter f = new DataFormatter();
            for (Row r : wb.getSheetAt(0)) {
                if (r.getRowNum() > 0) { // como la lista de Mariano Max: Descripción, Presentación, U. x Bulto, PRECIO, Código, PEDIDO, UNIDADES
                    unidadesPorCodigo.put(f.formatCellValue(r.getCell(4)), f.formatCellValue(r.getCell(5)) + "+" + f.formatCellValue(r.getCell(6)));
                }
            }
        }
        assertThat(unidadesPorCodigo.get(codigoA)).isEqualTo("1+1");
        assertThat(unidadesPorCodigo.get(codigoB)).isEqualTo("0+5");
    }

    @Test
    void elReporteSumaVentasCostoYGananciaPorProducto() throws Exception {
        String hoy = java.time.LocalDate.now().toString();
        JsonNode reporte = json(mockMvc.perform(get("/api/reportes?desde=%s&hasta=%s&agrupacion=DIA".formatted(hoy, hoy))
                .header("Authorization", admin)).andExpect(status().isOk()));
        JsonNode aceite = null;
        for (JsonNode p : reporte.get("productos")) {
            if (p.get("nombre").asText().equals("ACEITE " + sufijo)) aceite = p;
        }
        assertThat(aceite).isNotNull();
        assertThat(aceite.get("unidades").asLong()).isEqualTo(13);
        assertThat(aceite.get("costo").decimalValue()).isEqualByComparingTo("1300");
        assertThat(aceite.get("pedidos").asLong()).isEqualTo(2);
        assertThat(aceite.get("ganancia").decimalValue())
                .isEqualByComparingTo(aceite.get("vendido").decimalValue().subtract(aceite.get("costo").decimalValue()));
        assertThat(reporte.get("serie")).hasSize(1);
        assertThat(reporte.get("totales").get("vendido").decimalValue())
                .isEqualByComparingTo(reporte.get("serie").get(0).get("vendido").decimalValue());

        // Semana y mes también arman la serie; el vendedor no ve reportes.
        mockMvc.perform(get("/api/reportes?desde=2026-01-01&hasta=%s&agrupacion=MES".formatted(hoy)).header("Authorization", admin))
                .andExpect(status().isOk());
        String email = "vend" + sufijo + "@x.com";
        mockMvc.perform(post("/api/usuarios").header("Authorization", admin).contentType("application/json")
                .content("{\"email\":\"%s\",\"password\":\"clave1234\",\"nombre\":\"V\",\"rol\":\"VENDEDOR\"}".formatted(email)));
        mockMvc.perform(get("/api/reportes?desde=%s&hasta=%s".formatted(hoy, hoy)).header("Authorization", login(email, "clave1234")))
                .andExpect(status().isForbidden());
    }

    private JsonNode enStock(String codigo) throws Exception {
        for (JsonNode s : json(mockMvc.perform(get("/api/stock").header("Authorization", admin)).andExpect(status().isOk()))) {
            if (s.get("codigoBarras").asText().equals(codigo)) return s;
        }
        throw new AssertionError("No está en stock " + codigo);
    }

    private JsonNode cerrar() throws Exception {
        return json(mockMvc.perform(post("/api/compras/cerrar/" + listaId).header("Authorization", admin)).andExpect(status().isOk()));
    }

    private JsonNode detalle(JsonNode compra) throws Exception {
        return detalle(compra.get("id").asLong());
    }

    private JsonNode detalle(long id) throws Exception {
        return json(mockMvc.perform(get("/api/compras/" + id).header("Authorization", admin)).andExpect(status().isOk()));
    }

    private static JsonNode item(JsonNode compra, long itemListaId) {
        for (JsonNode i : compra.get("items")) {
            if (i.get("itemListaId").asLong() == itemListaId) return i;
        }
        throw new AssertionError("No está el ítem " + itemListaId);
    }

    private long pedido(String items) throws Exception {
        return json(mockMvc.perform(post("/api/pedidos").header("Authorization", admin).contentType("application/json")
                .content(cuerpo(items))).andExpect(status().isCreated())).get("id").asLong();
    }

    /** Recorrido completo como en el negocio: dos clientes, uno baja su pedido, el remito cobra de más y después llega una parte. */
    @Test
    void recorridoCompletoConCobradoYNoVino() throws Exception {
        // A: 2 bultos de 12 = 24 u. a $100. Pedidos: cliente 1 = 6, cliente 2 = 7. El cliente 2 baja a 1 → piden 7.
        long compraId = cerrar().get("id").asLong();
        mockMvc.perform(put("/api/pedidos/" + pedido2).header("Authorization", admin).contentType("application/json")
                .content(cuerpo("{\"itemListaId\":%d,\"bultos\":0,\"unidades\":1}".formatted(itemA)))).andExpect(status().isOk());
        mockMvc.perform(post("/api/compras/" + compraId + "/confirmar").header("Authorization", admin)).andExpect(status().isOk());
        JsonNode c = json(mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/a-mano").header("Authorization", admin)));
        paso("1. Recepción a mano", c);
        assertThat(item(c, itemA).get("unidadesRecibidas").asInt()).isEqualTo(24);

        // El remito cobró las 24 pero solo vinieron 4: marco 20. Faltan 3 para los clientes.
        String marcar = "/api/compras/%d/recepcion/cobrado-sin-mandar/%d?unidades=%d";
        c = json(mockMvc.perform(put(marcar.formatted(compraId, itemA, 20)).header("Authorization", admin)).andExpect(status().isOk()));
        paso("2. Cobrado y no vino 20", c);
        assertThat(item(c, itemA).get("unidadesRecibidas").asInt()).isEqualTo(4);
        assertThat(item(c, itemA).get("faltaParaClientes").asInt()).isEqualTo(3);
        assertThat(c.get("notaCredito").get("total").asDouble()).isEqualTo(2000.0);
        assertThat(c.get("totalAPagar").asDouble()).isEqualTo(2900.0); // se le paga lo que cobró; vuelve con la nota

        // Aparecen más: en Llegó pongo 10. Lo no mandado pasa a 14 (10 + 14 = las 24 cobradas).
        c = json(mockMvc.perform(put("/api/compras/" + compraId + "/recepcion").header("Authorization", admin).contentType("application/json")
                .content("{\"items\":[{\"itemListaId\":%d,\"unidadesRecibidas\":10}]}".formatted(itemA))).andExpect(status().isOk()));
        paso("3. Llegó 10", c);
        assertThat(item(c, itemA).get("cobradoSinMandar").asInt()).isEqualTo(14);
        assertThat(item(c, itemA).get("faltaParaClientes").asInt()).isZero();
        assertThat(item(c, itemA).get("aStock").asInt()).isEqualTo(3);
        assertThat(c.get("notaCredito").get("total").asDouble()).isEqualTo(1400.0);

        // Cerrar: al depósito van 10 - 7 = 3 (no las 17 que no llegaron).
        c = json(mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/cerrar").header("Authorization", admin)).andExpect(status().isOk()));
        paso("4. Cerrar recepción", c);
        assertThat(enStock(codigoA).get("cantidad").asInt()).isEqualTo(3);

        // Entregar los dos pedidos.
        mockMvc.perform(post("/api/pedidos/" + pedido1 + "/entregar").header("Authorization", admin)).andExpect(status().isOk());
        mockMvc.perform(post("/api/pedidos/" + pedido2 + "/entregar").header("Authorization", admin)).andExpect(status().isOk());

        // Ya cerrada: marcar 3 más saca del depósito las 3; una más le quitaría a los clientes y no deja.
        c = json(mockMvc.perform(put(marcar.formatted(compraId, itemA, 17)).header("Authorization", admin)).andExpect(status().isOk()));
        paso("5. Cerrada: cobrado y no vino 17", c);
        assertThat(enStock(codigoA).get("cantidad").asInt()).isZero();
        assertThat(item(c, itemA).get("unidadesRecibidas").asInt()).isEqualTo(7);
        mockMvc.perform(put(marcar.formatted(compraId, itemA, 18)).header("Authorization", admin)).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/reabrir").header("Authorization", admin))
                .andExpect(status().isBadRequest()); // hay pedidos entregados
        long notaId = c.get("notaCredito").get("id").asLong();
        assertThat(c.get("notaCredito").get("total").asDouble()).isEqualTo(1700.0);

        // Compra siguiente al mismo proveedor: la nota se aplica y baja lo que hay que pagar.
        long jabon = json(mockMvc.perform(post("/api/productos").header("Authorization", admin).contentType("application/json")
                .content("{\"proveedorId\":%d,\"nombre\":\"JABON RC %s\",\"unidadesPorBulto\":10,\"costoUnitario\":300}"
                        .formatted(proveedorId, sufijo)))).get("id").asLong();
        long siguiente = json(mockMvc.perform(post("/api/compras/deposito").header("Authorization", admin).contentType("application/json")
                .content("{\"proveedorId\":%d}".formatted(proveedorId))).andExpect(status().isOk())).get("id").asLong();
        mockMvc.perform(put("/api/compras/" + siguiente + "/deposito/productos").header("Authorization", admin).contentType("application/json")
                .content("{\"productoId\":%d,\"bultos\":1}".formatted(jabon))).andExpect(status().isOk());
        mockMvc.perform(post("/api/compras/" + siguiente + "/confirmar").header("Authorization", admin)).andExpect(status().isOk());
        c = json(mockMvc.perform(post("/api/compras/" + siguiente + "/notas-credito/" + notaId).header("Authorization", admin))
                .andExpect(status().isOk()));
        paso("6. Compra siguiente con la nota", c);
        assertThat(c.get("totalAPagar").asDouble()).isEqualTo(3000.0 - 1700.0);
    }

    /** Remito PDF que cobra A pero no trae B (llegó igual), más cosas cargadas a mano y cobrado y no vino. */
    @Test
    void recorridoConRemitoPdfYCargasAMano() throws Exception {
        long compraId = cerrar().get("id").asLong(); // A: 24 u. para 13 pedidas (6 + 7); B: 10 u. para 3
        mockMvc.perform(post("/api/compras/" + compraId + "/confirmar").header("Authorization", admin)).andExpect(status().isOk());
        byte[] pdf = RemitoDePrueba.pdf("Presupuesto N\u00ba 40.001", "Fecha: 10/12/2026",
                "0000" + codigoA + " - ACEITE " + sufijo + " 12,00 2 110,00 2.640,00", "Importe total: 2.640,00");
        JsonNode c = json(mockMvc.perform(multipart("/api/compras/" + compraId + "/recepcion/remito")
                .file(new MockMultipartFile("archivo", "remito.pdf", "application/pdf", pdf)).header("Authorization", admin))
                .andExpect(status().isOk()));
        paso("R1. Remito: A 24 a $110, B no figura", c);
        pasoB(c);
        assertThat(item(c, itemB).get("faltaParaClientes").asInt()).isEqualTo(3);

        // B llegó aunque no está en el remito (no lo cobró): se agrega a mano.
        String agregar = "{\"productoId\":%d,\"bultos\":%d,\"unidades\":%d,\"costoUnitario\":%s}";
        long productoA = item(c, itemA).get("productoId").asLong(), productoB = item(c, itemB).get("productoId").asLong();
        c = json(mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/productos").header("Authorization", admin)
                .contentType("application/json").content(agregar.formatted(productoB, 1, 0, "50"))).andExpect(status().isOk()));
        paso("R2. A mano: B 1 bulto", c);
        pasoB(c);

        // De A cobró 24 y mandó 14: marco 10.
        String marcar = "/api/compras/%d/recepcion/cobrado-sin-mandar/%d?unidades=%d";
        c = json(mockMvc.perform(put(marcar.formatted(compraId, itemA, 10)).header("Authorization", admin)).andExpect(status().isOk()));
        paso("R3. A: cobrado y no vino 10", c);

        // Aparecen 2 más de A: "Agregar algo que llegó" las suma y lo no mandado baja a 8.
        c = json(mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/productos").header("Authorization", admin)
                .contentType("application/json").content(agregar.formatted(productoA, 0, 2, "null"))).andExpect(status().isOk()));
        paso("R4. A mano: A +2", c);
        assertThat(item(c, itemA).get("unidadesRecibidas").asInt()).isEqualTo(16);
        assertThat(item(c, itemA).get("cobradoSinMandar").asInt()).isEqualTo(8);
        assertThat(c.get("notaCredito").get("total").asDouble()).isEqualTo(880.0);
        assertThat(c.get("totalAPagar").asDouble()).isEqualTo(2640.0); // lo que dice el remito

        c = json(mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/cerrar").header("Authorization", admin)).andExpect(status().isOk()));
        paso("R5. Cerrar", c);
        pasoB(c);
        assertThat(enStock(codigoA).get("cantidad").asInt()).isEqualTo(3);
        assertThat(enStock(codigoB).get("cantidad").asInt()).isEqualTo(7);
        // Los clientes reciben lo que pidieron, al precio acordado.
        JsonNode p1 = json(mockMvc.perform(get("/api/pedidos/" + pedido1).header("Authorization", admin)));
        JsonNode p2 = json(mockMvc.perform(get("/api/pedidos/" + pedido2).header("Authorization", admin)));
        System.out.println("PASO| Pedido 1: " + p1.get("items").size() + " líneas, total " + p1.get("total") + ", faltantes " + p1.get("faltantes").size()
                + " | Pedido 2: total " + p2.get("total") + ", faltantes " + p2.get("faltantes").size());
        assertThat(p1.get("faltantes")).isEmpty();
        assertThat(p2.get("faltantes")).isEmpty();
    }

    /** El remito trae un reemplazo (producto del proveedor que no está en la lista) y uno nuevo: se reciben como los demás. */
    @Test
    void loQueTraeElRemitoFueraDeLaListaSeRecibeAlDepositoOSeDevuelve() throws Exception {
        long compraId = cerrar().get("id").asLong(); // A: 24 u. para 13; B: 10 u. para 3
        mockMvc.perform(post("/api/compras/" + compraId + "/confirmar").header("Authorization", admin)).andExpect(status().isOk());
        String codigoC = "77" + (System.nanoTime() % 100000000L + 100000000L) + "55";
        long productoC = json(mockMvc.perform(post("/api/productos").header("Authorization", admin).contentType("application/json")
                .content("{\"proveedorId\":%d,\"codigoBarras\":\"%s\",\"nombre\":\"ACEITE OLIVA %s\",\"unidadesPorBulto\":6,\"costoUnitario\":70}"
                        .formatted(proveedorId, codigoC, sufijo)))).get("id").asLong();
        String codigoNuevo = "78" + (System.nanoTime() % 100000000L + 100000000L) + "99";
        byte[] pdf = RemitoDePrueba.pdf("Presupuesto N\u00ba 40.002", "Fecha: 10/12/2026",
                "0000" + codigoA + " - ACEITE " + sufijo + " 12,00 2 100,00 2.400,00",
                codigoB + " - GASEOSA " + sufijo + " 10,00 1 50,00 500,00",
                codigoC + " - ACEITE DE OLIVA REEMPLAZO 6,00 1 80,00 480,00",
                codigoNuevo + " - GALLETITA NUEVA " + sufijo + " 20,00 1 30,00 600,00",
                "Importe total: 3.980,00");
        JsonNode c = json(mockMvc.perform(multipart("/api/compras/" + compraId + "/recepcion/remito")
                .file(new MockMultipartFile("archivo", "remito.pdf", "application/pdf", pdf)).header("Authorization", admin))
                .andExpect(status().isOk()));
        assertThat(c.get("sinProducto")).hasSize(2);
        JsonNode renglonC = null, renglonNuevo = null;
        for (JsonNode r : c.get("sinProducto")) {
            if (r.get("codigos").asText().contains(codigoC)) renglonC = r; else renglonNuevo = r;
        }
        assertThat(renglonC.get("sugeridoId").asLong()).isEqualTo(productoC); // lo reconoce por el código
        assertThat(renglonNuevo.get("sugeridoId").isNull()).isTrue();

        // El reemplazo: producto existente. El nuevo: se crea con los datos del remito.
        String recibir = "/api/compras/" + compraId + "/recepcion/sin-producto/";
        mockMvc.perform(post(recibir + renglonC.get("id").asLong()).header("Authorization", admin).contentType("application/json")
                .content("{\"productoId\":%d}".formatted(productoC))).andExpect(status().isOk());
        c = json(mockMvc.perform(post(recibir + renglonNuevo.get("id").asLong()).header("Authorization", admin)
                .contentType("application/json").content("{\"productoId\":null}")).andExpect(status().isOk()));
        assertThat(c.get("sinProducto")).isEmpty();
        JsonNode itemC = porCodigo(c, codigoC), itemNuevo = porCodigo(c, codigoNuevo);
        assertThat(itemC.get("unidadesCompradas").asInt()).isZero();
        assertThat(itemC.get("unidadesRecibidas").asInt()).isEqualTo(6);
        assertThat(itemC.get("extra").asInt()).isEqualTo(6);
        assertThat(itemC.get("costoRemito").asDouble()).isEqualTo(80.0);
        assertThat(itemNuevo.get("nombre").asText()).startsWith("GALLETITA NUEVA");
        assertThat(itemNuevo.get("unidadesRecibidas").asInt()).isEqualTo(20);
        assertThat(c.get("pendientes").asInt()).isEqualTo(2); // C y el nuevo: decidir qué hacer con lo de más

        // Volver a cargar el mismo remito: los reconoce solos.
        c = json(mockMvc.perform(multipart("/api/compras/" + compraId + "/recepcion/remito")
                .file(new MockMultipartFile("archivo", "remito.pdf", "application/pdf", pdf)).header("Authorization", admin))
                .andExpect(status().isOk()));
        assertThat(c.get("sinProducto")).isEmpty();
        assertThat(porCodigo(c, codigoC).get("unidadesRecibidas").asInt()).isEqualTo(6);

        // Del nuevo cobró 20 y mandó 15: se marca; lo que vino se devuelve. El reemplazo y lo de más de A, al depósito.
        long itemNuevoId = porCodigo(c, codigoNuevo).get("itemListaId").asLong(), itemCId = porCodigo(c, codigoC).get("itemListaId").asLong();
        c = json(mockMvc.perform(put("/api/compras/%d/recepcion/cobrado-sin-mandar/%d?unidades=5".formatted(compraId, itemNuevoId))
                .header("Authorization", admin)).andExpect(status().isOk()));
        assertThat(c.get("notaCredito").get("total").asDouble()).isEqualTo(150.0);
        String destino = "{\"itemListaId\":%d,\"unidadesRecibidas\":%d,\"destinoExtra\":\"%s\"}";
        mockMvc.perform(put("/api/compras/" + compraId + "/recepcion").header("Authorization", admin).contentType("application/json")
                .content("{\"items\":[" + destino.formatted(itemA, 24, "STOCK") + "," + destino.formatted(itemCId, 6, "STOCK") + ","
                        + destino.formatted(itemNuevoId, 15, "DEVUELTO") + "]}")).andExpect(status().isOk());
        c = json(mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/cerrar").header("Authorization", admin)).andExpect(status().isOk()));
        assertThat(enStock(codigoA).get("cantidad").asInt()).isEqualTo(11);
        assertThat(enStock(codigoB).get("cantidad").asInt()).isEqualTo(7);
        assertThat(enStock(codigoC).get("cantidad").asInt()).isEqualTo(6);
        assertThat(enStock(codigoC).get("costoUnitario").asDouble()).isEqualTo(80.0);
        JsonNode movs = json(mockMvc.perform(get("/api/stock/" + productoC + "/movimientos").header("Authorization", admin)));
        assertThat(movs.get(0).get("compraId").asLong()).isEqualTo(compraId); // trazabilidad: entró con esta compra
        assertThat(json(mockMvc.perform(get("/api/stock").header("Authorization", admin))).findValues("codigoBarras").stream()
                .noneMatch(v -> v.asText().equals(codigoNuevo))).isTrue(); // se devolvió
        assertThat(c.get("totalAPagar").asDouble()).isEqualTo(3980.0);
        // No aparecen en la lista de la semana que ven los clientes.
        assertThat(json(mockMvc.perform(get("/api/listas/" + listaId + "/items").header("Authorization", admin)))
                .findValues("codigoBarras").stream().map(JsonNode::asText)).doesNotContain(codigoC, codigoNuevo);
    }

    private static JsonNode porCodigo(JsonNode compra, String codigo) {
        for (JsonNode i : compra.get("items")) if (i.get("codigoBarras").asText().equals(codigo)) return i;
        throw new AssertionError("No está en la compra: " + codigo);
    }

    private void pasoB(JsonNode c) {
        for (JsonNode i : c.get("items")) {
            if (i.get("itemListaId").asLong() != itemB) continue;
            System.out.println("PASO|     B: comprado " + i.get("unidadesCompradas") + " clientes " + i.get("unidadesPedidas")
                    + " llegó " + i.get("unidadesRecibidas") + " falta-clientes " + i.get("faltaParaClientes") + " extra "
                    + i.get("extra") + " a-stock " + i.get("aStock"));
        }
    }

    private void paso(String titulo, JsonNode c) throws Exception {
        JsonNode a = null;
        for (JsonNode i : c.get("items")) if (i.get("itemListaId").asLong() == itemA) a = i;
        int stock = 0;
        for (JsonNode s : json(mockMvc.perform(get("/api/stock").header("Authorization", admin)))) {
            if (s.get("codigoBarras").asText().equals(codigoA)) stock = s.get("cantidad").asInt();
        }
        System.out.println("PASO| " + titulo + " | estado " + c.get("estado").asText()
                + (a == null ? "" : " | comprado " + a.get("unidadesCompradas") + " clientes " + a.get("unidadesPedidas")
                + " llegó " + a.get("unidadesRecibidas") + " cobrado-no-vino " + a.get("cobradoSinMandar")
                + " falta-clientes " + a.get("faltaParaClientes") + " a-stock " + a.get("aStock"))
                + " | stock " + stock + " | nota " + (c.get("notaCredito").isNull() ? "-" : c.get("notaCredito").get("total"))
                + " | a pagar " + c.get("totalAPagar"));
    }

    @Test
    void loQueLlegoYNoFiguraEnElRemitoSeAgregaAMano() throws Exception {
        long compraId = cerrar().get("id").asLong(); // B: 1 bulto de 10 para 3 pedidas
        mockMvc.perform(post("/api/compras/" + compraId + "/confirmar").header("Authorization", admin)).andExpect(status().isOk());
        String agregar = "{\"productoId\":%d,\"bultos\":%d,\"unidades\":%d,\"costoUnitario\":%s}";
        long productoB = item(detalle(compraId), itemB).get("productoId").asLong();
        // Antes de empezar la recepción no se puede.
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/productos").header("Authorization", admin)
                .contentType("application/json").content(agregar.formatted(productoB, 1, 0, "null"))).andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/a-mano").header("Authorization", admin)).andExpect(status().isOk());
        // El remito no traía la gaseosa: figura que no llegó.
        mockMvc.perform(put("/api/compras/" + compraId + "/recepcion").header("Authorization", admin).contentType("application/json")
                .content("{\"items\":[{\"itemListaId\":%d,\"unidadesRecibidas\":0}]}".formatted(itemB))).andExpect(status().isOk());

        // Llegó igual: 1 bulto y 2 sueltas a $48.
        JsonNode b = item(json(mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/productos").header("Authorization", admin)
                .contentType("application/json").content(agregar.formatted(productoB, 1, 2, "48")))
                .andExpect(status().isOk())), itemB);
        assertThat(b.get("unidadesRecibidas").asInt()).isEqualTo(12);
        assertThat(b.get("costoRemito").asDouble()).isEqualTo(48.0);
        assertThat(b.get("extra").asInt()).isEqualTo(2); // sobre lo comprado (10)

        // Un producto de otro proveedor no.
        long otroProveedor = json(mockMvc.perform(post("/api/proveedores").header("Authorization", admin)
                .contentType("application/json").content("{\"nombre\":\"Otro " + sufijo + "\"}"))).get("id").asLong();
        long ajeno = json(mockMvc.perform(post("/api/productos").header("Authorization", admin).contentType("application/json")
                .content("{\"proveedorId\":%d,\"nombre\":\"AJENO %s\",\"unidadesPorBulto\":6,\"costoUnitario\":10}"
                        .formatted(otroProveedor, sufijo)))).get("id").asLong();
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/productos").header("Authorization", admin)
                .contentType("application/json").content(agregar.formatted(ajeno, 1, 0, "null"))).andExpect(status().isBadRequest());
    }

    @Test
    void loCobradoYNoMandadoArmaUnaNotaDeCreditoQueSeAplicaEnLaCompraSiguiente() throws Exception {
        long compraId = cerrar().get("id").asLong(); // B: 1 bulto de 10 a $50
        mockMvc.perform(post("/api/compras/" + compraId + "/confirmar").header("Authorization", admin)).andExpect(status().isOk());
        String marcar = "/api/compras/%d/recepcion/cobrado-sin-mandar/%d?unidades=%d";
        // Antes de la recepción no se puede.
        mockMvc.perform(put(marcar.formatted(compraId, itemB, 2)).header("Authorization", admin)).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/a-mano").header("Authorization", admin)).andExpect(status().isOk());

        // La gaseosa: el remito cobró 10 pero vinieron 8. Marcarlo baja lo que llegó; no se marca más de lo que figura.
        mockMvc.perform(put(marcar.formatted(compraId, itemB, 11)).header("Authorization", admin)).andExpect(status().isBadRequest());
        JsonNode compra = json(mockMvc.perform(put(marcar.formatted(compraId, itemB, 2)).header("Authorization", admin))
                .andExpect(status().isOk()));
        assertThat(item(compra, itemB).get("cobradoSinMandar").asInt()).isEqualTo(2);
        assertThat(item(compra, itemB).get("unidadesRecibidas").asInt()).isEqualTo(8);
        JsonNode nota = compra.get("notaCredito");
        assertThat(nota.get("total").asDouble()).isEqualTo(100.0);
        assertThat(nota.get("items")).hasSize(1);
        assertThat(nota.get("compraAplicadaId").isNull()).isTrue();
        assertThat(compra.get("creditosDisponibles")).isEmpty(); // no se aplica en la misma compra
        long notaId;
        // Si después llega una más, deja de estar "cobrada y no mandada": llegó + no mandado no pasa de lo cobrado.
        String llego = "{\"items\":[{\"itemListaId\":%d,\"unidadesRecibidas\":%d}]}";
        compra = json(mockMvc.perform(put("/api/compras/" + compraId + "/recepcion").header("Authorization", admin)
                .contentType("application/json").content(llego.formatted(itemB, 9))).andExpect(status().isOk()));
        assertThat(item(compra, itemB).get("cobradoSinMandar").asInt()).isEqualTo(1);
        assertThat(compra.get("notaCredito").get("total").asDouble()).isEqualTo(50.0);
        // Llegó todo: la nota desaparece; se vuelve a marcar 2.
        compra = json(mockMvc.perform(put("/api/compras/" + compraId + "/recepcion").header("Authorization", admin)
                .contentType("application/json").content(llego.formatted(itemB, 12))).andExpect(status().isOk()));
        assertThat(item(compra, itemB).get("cobradoSinMandar").asInt()).isZero();
        assertThat(compra.get("notaCredito").isNull()).isTrue();
        mockMvc.perform(put("/api/compras/" + compraId + "/recepcion").header("Authorization", admin)
                .contentType("application/json").content(llego.formatted(itemB, 10))).andExpect(status().isOk());
        nota = json(mockMvc.perform(put(marcar.formatted(compraId, itemB, 2)).header("Authorization", admin))
                .andExpect(status().isOk())).get("notaCredito");
        notaId = nota.get("id").asLong();
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/cerrar").header("Authorization", admin)).andExpect(status().isOk());

        // La compra siguiente al mismo proveedor la ve y la aplica.
        long jabon = json(mockMvc.perform(post("/api/productos").header("Authorization", admin).contentType("application/json")
                .content("{\"proveedorId\":%d,\"nombre\":\"JABON NC %s\",\"unidadesPorBulto\":6,\"costoUnitario\":75}"
                        .formatted(proveedorId, sufijo)))).get("id").asLong();
        long siguiente = json(mockMvc.perform(post("/api/compras/deposito").header("Authorization", admin).contentType("application/json")
                .content("{\"proveedorId\":%d}".formatted(proveedorId))).andExpect(status().isOk())).get("id").asLong();
        mockMvc.perform(put("/api/compras/" + siguiente + "/deposito/productos").header("Authorization", admin).contentType("application/json")
                .content("{\"productoId\":%d,\"bultos\":2}".formatted(jabon))).andExpect(status().isOk());
        JsonNode otra = json(mockMvc.perform(post("/api/compras/" + siguiente + "/confirmar").header("Authorization", admin))
                .andExpect(status().isOk()));
        assertThat(otra.get("creditosDisponibles")).hasSize(1);
        assertThat(otra.get("totalAPagar").asDouble()).isEqualTo(900.0);
        assertThat(json(mockMvc.perform(get("/api/compras/notas-credito/pendientes").header("Authorization", admin)))
                .findValues("id").stream().anyMatch(v -> v.asLong() == notaId)).isTrue();

        otra = json(mockMvc.perform(post("/api/compras/" + siguiente + "/notas-credito/" + notaId).header("Authorization", admin))
                .andExpect(status().isOk()));
        assertThat(otra.get("notasAplicadas")).hasSize(1);
        assertThat(otra.get("creditosDisponibles")).isEmpty();
        assertThat(otra.get("totalAPagar").asDouble()).isEqualTo(800.0);
        // Ya aplicada: la compra de origen no puede cambiar lo marcado, ni se aplica dos veces.
        mockMvc.perform(put(marcar.formatted(compraId, itemB, 3)).header("Authorization", admin)).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/compras/" + siguiente + "/notas-credito/" + notaId).header("Authorization", admin))
                .andExpect(status().isBadRequest());

        // Desaplicar la deja disponible otra vez.
        otra = json(mockMvc.perform(delete("/api/compras/" + siguiente + "/notas-credito/" + notaId).header("Authorization", admin))
                .andExpect(status().isOk()));
        assertThat(otra.get("totalAPagar").asDouble()).isEqualTo(900.0);

        // Con la recepción cerrada corrige el depósito: llegaron 8 para 3 pedidas (5 al stock).
        assertThat(enStock(codigoB).get("cantidad").asInt()).isEqualTo(5);
        JsonNode cerrada = json(mockMvc.perform(put(marcar.formatted(compraId, itemB, 4)).header("Authorization", admin))
                .andExpect(status().isOk()));
        assertThat(item(cerrada, itemB).get("unidadesRecibidas").asInt()).isEqualTo(6);
        assertThat(enStock(codigoB).get("cantidad").asInt()).isEqualTo(3);
        // Lo que se llevaron los clientes no se toca.
        mockMvc.perform(put(marcar.formatted(compraId, itemB, 8)).header("Authorization", admin)).andExpect(status().isBadRequest());
        // Sin nada marcado vuelve todo al depósito y la nota desaparece.
        cerrada = json(mockMvc.perform(put(marcar.formatted(compraId, itemB, 0)).header("Authorization", admin)).andExpect(status().isOk()));
        assertThat(cerrada.get("notaCredito").isNull()).isTrue();
        assertThat(item(cerrada, itemB).get("unidadesRecibidas").asInt()).isEqualTo(10);
        assertThat(enStock(codigoB).get("cantidad").asInt()).isEqualTo(7);
    }

    @Test
    void laCompraParaElDepositoLlevaProductosCargadosAManoYTodoEntraAlStock() throws Exception {
        // Alta a mano: sin código de barras le pone uno interno; con código repetido no deja.
        JsonNode jabon = json(mockMvc.perform(post("/api/productos").header("Authorization", admin).contentType("application/json")
                .content("{\"proveedorId\":%d,\"nombre\":\"JABON %s\",\"presentacion\":\"200 g\",\"unidadesPorBulto\":6,\"costoUnitario\":80}"
                        .formatted(proveedorId, sufijo))).andExpect(status().isCreated()));
        long jabonId = jabon.get("id").asLong();
        assertThat(jabon.get("codigoBarras").asText()).isEqualTo("MAN-%06d".formatted(jabonId));
        assertThat(jabon.get("estadoRevision").asText()).isEqualTo("REVISADO");
        mockMvc.perform(post("/api/productos").header("Authorization", admin).contentType("application/json")
                .content("{\"proveedorId\":%d,\"codigoBarras\":\"%s\",\"nombre\":\"Otro\",\"unidadesPorBulto\":1,\"costoUnitario\":1}"
                        .formatted(proveedorId, codigoA))).andExpect(status().isConflict());

        // La compra: el producto nuevo y uno de la lista de la semana; no toca la compra de la semana.
        long compraId = json(mockMvc.perform(post("/api/compras/deposito").header("Authorization", admin).contentType("application/json")
                .content("{\"proveedorId\":%d}".formatted(proveedorId))).andExpect(status().isOk())).get("id").asLong();
        mockMvc.perform(post("/api/compras/" + compraId + "/confirmar").header("Authorization", admin)).andExpect(status().isBadRequest());
        String producto = "{\"productoId\":%d,\"bultos\":%d,\"costoUnitario\":%s}";
        mockMvc.perform(put("/api/compras/" + compraId + "/deposito/productos").header("Authorization", admin).contentType("application/json")
                .content(producto.formatted(jabonId, 2, "75"))).andExpect(status().isOk());
        long aceiteId = enLista(codigoA);
        JsonNode compra = json(mockMvc.perform(put("/api/compras/" + compraId + "/deposito/productos").header("Authorization", admin)
                .contentType("application/json").content(producto.formatted(aceiteId, 1, "null"))).andExpect(status().isOk()));
        assertThat(compra.get("deposito").asBoolean()).isTrue();
        assertThat(compra.get("items")).hasSize(2);
        assertThat(compra.get("totalCosto").asDouble()).isEqualTo(2 * 6 * 75 + 12 * 100);
        // Sacar un producto y volver a ponerlo.
        long itemAceite = 0;
        for (JsonNode i : compra.get("items")) if (i.get("codigoBarras").asText().equals(codigoA)) itemAceite = i.get("itemListaId").asLong();
        assertThat(json(mockMvc.perform(delete("/api/compras/" + compraId + "/deposito/productos/" + itemAceite).header("Authorization", admin))
                .andExpect(status().isOk())).get("items")).hasSize(1);
        mockMvc.perform(put("/api/compras/" + compraId + "/deposito/productos").header("Authorization", admin).contentType("application/json")
                .content(producto.formatted(aceiteId, 1, "null"))).andExpect(status().isOk());

        // No aparece en las listas de proveedores ni en la semana; la semana sigue tomando pedidos.
        assertThat(json(mockMvc.perform(get("/api/listas").header("Authorization", admin))).findValues("estado").stream()
                .noneMatch(e -> e.asText().equals("DEPOSITO"))).isTrue();
        assertThat(cerrar().get("items")).hasSize(2);

        // Confirmar, recibir a mano y cerrar: todo al depósito, el producto queda con el costo de la compra.
        mockMvc.perform(post("/api/compras/" + compraId + "/confirmar").header("Authorization", admin)).andExpect(status().isOk());
        mockMvc.perform(get("/api/compras/" + compraId + "/excel").header("Authorization", admin)).andExpect(status().isOk());
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/a-mano").header("Authorization", admin)).andExpect(status().isOk());
        mockMvc.perform(post("/api/compras/" + compraId + "/recepcion/cerrar").header("Authorization", admin)).andExpect(status().isOk());
        JsonNode enDeposito = enStock("MAN-%06d".formatted(jabonId));
        assertThat(enDeposito.get("cantidad").asInt()).isEqualTo(12);
        assertThat(enDeposito.get("costoUnitario").asDouble()).isEqualTo(75.0);
        assertThat(enStock(codigoA).get("cantidad").asInt()).isEqualTo(12);
        assertThat(json(mockMvc.perform(get("/api/productos?proveedorId=" + proveedorId).header("Authorization", admin))).findValues("costoUnitario")
                .stream().map(JsonNode::asDouble).toList()).contains(75.0);

        // El dueño corrige el costo desde Productos: cambia el del depósito y el de la lista de la semana.
        String edicion = "{\"nombre\":\"%s\",\"unidadesPorBulto\":%d,\"revisado\":true,\"costoUnitario\":%s}";
        mockMvc.perform(put("/api/productos/" + jabonId).header("Authorization", admin).contentType("application/json")
                .content(edicion.formatted("JABON " + sufijo, 6, "90"))).andExpect(status().isOk());
        assertThat(enStock("MAN-%06d".formatted(jabonId)).get("costoUnitario").asDouble()).isEqualTo(90.0);
        JsonNode aceite = json(mockMvc.perform(put("/api/productos/" + aceiteId).header("Authorization", admin).contentType("application/json")
                .content(edicion.formatted("ACEITE " + sufijo, 12, "110"))).andExpect(status().isOk()));
        assertThat(aceite.get("costoUnitario").asDouble()).isEqualTo(110.0);
        assertThat(enStock(codigoA).get("costoUnitario").asDouble()).isEqualTo(110.0);
        for (JsonNode i : json(mockMvc.perform(get("/api/listas/" + listaId + "/items").header("Authorization", admin)))) {
            if (i.get("codigoBarras").asText().equals(codigoA)) assertThat(i.get("costoUnitario").asDouble()).isEqualTo(110.0);
        }
    }

    @Test
    void laCompraParaElDepositoEnBorradorSeDescarta() throws Exception {
        long compraId = json(mockMvc.perform(post("/api/compras/deposito").header("Authorization", admin).contentType("application/json")
                .content("{\"proveedorId\":%d}".formatted(proveedorId)))).get("id").asLong();
        mockMvc.perform(put("/api/compras/" + compraId + "/deposito/productos").header("Authorization", admin).contentType("application/json")
                .content("{\"productoId\":%d,\"bultos\":1}".formatted(enLista(codigoB)))).andExpect(status().isOk());
        mockMvc.perform(delete("/api/compras/" + compraId).header("Authorization", admin)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/compras/" + compraId).header("Authorization", admin)).andExpect(status().isNotFound());
    }

    private long enLista(String codigo) throws Exception {
        for (JsonNode i : json(mockMvc.perform(get("/api/listas/" + listaId + "/items").header("Authorization", admin)))) {
            if (i.get("codigoBarras").asText().equals(codigo)) return i.get("productoId").asLong();
        }
        throw new AssertionError(codigo);
    }

    private String cuerpo(String items) {
        return "{\"clienteId\":%d,\"items\":[%s]}".formatted(clienteId, items);
    }

    private String login(String email, String password) throws Exception {
        return "Bearer " + json(mockMvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))).get("token").asText();
    }

    private JsonNode json(ResultActions acciones) throws Exception {
        return mapper.readTree(acciones.andReturn().getResponse().getContentAsString());
    }
}
