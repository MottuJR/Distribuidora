package com.distribuidora.pedidos;

import com.distribuidora.AbstractIntegrationTest;
import com.distribuidora.listas.ExcelDePrueba;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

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
