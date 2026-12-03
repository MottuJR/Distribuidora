package com.distribuidora.cobros;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Cobros (efectivo + varias transferencias), comprobantes, anulación y cuenta corriente. */
class CobroIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper mapper = new ObjectMapper();
    private final String sufijo = UUID.randomUUID().toString().substring(0, 6);

    private String admin;
    private long clienteId;
    private long pedidoId;     // entregado por $10.000
    private long cuentaA;
    private long cuentaB;

    @BeforeEach
    void preparar() throws Exception {
        admin = login("admin@distribuidora.local", "changeme123");
        long proveedorId = json(mockMvc.perform(post("/api/proveedores").header("Authorization", admin)
                .contentType("application/json").content("{\"nombre\":\"Prov " + sufijo + "\"}"))).get("id").asLong();
        mockMvc.perform(multipart("/api/listas").file(new MockMultipartFile("archivo", "l.xlsx", null,
                        ExcelDePrueba.lista(new Object[]{"C" + sufijo, "YERBA", "1 kg", 10, 1000})))
                .param("proveedorId", String.valueOf(proveedorId)).header("Authorization", admin)).andExpect(status().isOk());
        long itemId = 0;
        for (JsonNode i : json(mockMvc.perform(get("/api/semana").header("Authorization", admin)))) {
            if (i.get("codigoBarras").asText().equals("C" + sufijo)) itemId = i.get("itemId").asLong();
        }
        clienteId = crearCliente("Cliente " + sufijo);
        pedidoId = json(mockMvc.perform(post("/api/pedidos").header("Authorization", admin).contentType("application/json")
                .content("{\"clienteId\":%d,\"items\":[{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0}]}".formatted(clienteId, itemId)))
                .andExpect(status().isCreated())).get("id").asLong();
        mockMvc.perform(post("/api/pedidos/" + pedidoId + "/entregar").header("Authorization", admin)).andExpect(status().isOk());
        cuentaA = crearCuenta("MP Juan " + sufijo);
        cuentaB = crearCuenta("Banco " + sufijo);
    }

    @Test
    void unCobroMixtoBajaElSaldoYQuedaEnLaCuentaCorriente() throws Exception {
        assertThat(saldo()).isEqualTo("10000");
        JsonNode cobro = cobrar("""
                {"tipo":"EFECTIVO","monto":4000},
                {"tipo":"TRANSFERENCIA","monto":3000,"cuentaDestinoId":%d},
                {"tipo":"TRANSFERENCIA","monto":1000,"cuentaDestinoId":%d}""".formatted(cuentaA, cuentaB), pedidoId);

        assertThat(cobro.get("total").decimalValue()).isEqualByComparingTo("8000");
        assertThat(cobro.get("medios")).hasSize(3);
        assertThat(saldo()).isEqualTo("2000");

        JsonNode cuenta = json(mockMvc.perform(get("/api/cuenta-corriente/" + clienteId).header("Authorization", admin)));
        assertThat(cuenta.get("movimientos")).hasSize(2);
        JsonNode ultimo = cuenta.get("movimientos").get(0); // más reciente primero
        assertThat(ultimo.get("tipo").asText()).isEqualTo("COBRO");
        assertThat(ultimo.get("saldo").decimalValue()).isEqualByComparingTo("2000");
        assertThat(ultimo.get("descripcion").asText()).contains("efectivo", "MP Juan");
        assertThat(ultimo.get("usuarioNombre").asText()).isNotBlank(); // quién cobró
        assertThat(cuenta.get("movimientos").get(1).get("usuarioNombre").asText()).isNotBlank(); // quién vendió

        // Pagó de más: queda saldo a favor.
        cobrar("{\"tipo\":\"EFECTIVO\",\"monto\":5000}", null);
        assertThat(saldo()).isEqualTo("-3000");
    }

    @Test
    void validaTransferenciasYPedidoDelCliente() throws Exception {
        mockMvc.perform(post("/api/cobros").header("Authorization", admin).contentType("application/json")
                        .content(body("{\"tipo\":\"TRANSFERENCIA\",\"monto\":100}", null)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/cobros").header("Authorization", admin).contentType("application/json")
                        .content(body("{\"tipo\":\"EFECTIVO\",\"monto\":0}", null)))
                .andExpect(status().isBadRequest());
        long otroCliente = crearCliente("Otro " + sufijo);
        mockMvc.perform(post("/api/cobros").header("Authorization", admin).contentType("application/json")
                        .content("{\"clienteId\":%d,\"pedidoId\":%d,\"medios\":[{\"tipo\":\"EFECTIVO\",\"monto\":10}]}"
                                .formatted(otroCliente, pedidoId)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void comprobanteDeTransferencia() throws Exception {
        JsonNode cobro = cobrar("""
                {"tipo":"EFECTIVO","monto":100},
                {"tipo":"TRANSFERENCIA","monto":200,"cuentaDestinoId":%d}""".formatted(cuentaA), null);
        long cobroId = cobro.get("id").asLong();
        long efectivo = 0, transferencia = 0;
        for (JsonNode m : cobro.get("medios")) {
            if (m.get("tipo").asText().equals("EFECTIVO")) efectivo = m.get("id").asLong();
            else transferencia = m.get("id").asLong();
        }
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};

        JsonNode conComprobante = json(mockMvc.perform(multipart("/api/cobros/%d/medios/%d/comprobante".formatted(cobroId, transferencia))
                .file(new MockMultipartFile("archivo", "transf.png", "image/png", png)).header("Authorization", admin))
                .andExpect(status().isOk()));
        long comprobanteId = 0;
        for (JsonNode m : conComprobante.get("medios")) {
            if (m.get("id").asLong() == transferencia) comprobanteId = m.get("comprobanteId").asLong();
        }
        mockMvc.perform(get("/api/comprobantes/" + comprobanteId).header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(content().bytes(png));

        mockMvc.perform(multipart("/api/cobros/%d/medios/%d/comprobante".formatted(cobroId, efectivo))
                .file(new MockMultipartFile("archivo", "x.png", "image/png", png)).header("Authorization", admin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(multipart("/api/cobros/%d/medios/%d/comprobante".formatted(cobroId, transferencia))
                .file(new MockMultipartFile("archivo", "x.txt", "text/plain", png)).header("Authorization", admin))
                .andExpect(status().isBadRequest());
    }

    @Test
    void soloElDuenoAnulaYUnCobroAnuladoNoCuenta() throws Exception {
        String vendedor = crearUsuario("VENDEDOR");
        JsonNode cobro = json(mockMvc.perform(post("/api/cobros").header("Authorization", vendedor)
                .contentType("application/json").content(body("{\"tipo\":\"EFECTIVO\",\"monto\":6000}", pedidoId)))
                .andExpect(status().isCreated()));
        long id = cobro.get("id").asLong();
        assertThat(saldo()).isEqualTo("4000");

        mockMvc.perform(post("/api/cobros/" + id + "/anular").header("Authorization", vendedor)
                .contentType("application/json").content("{\"motivo\":\"error\"}")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/cobros/" + id + "/anular").header("Authorization", admin)
                .contentType("application/json").content("{\"motivo\":\" \"}")).andExpect(status().isBadRequest());
        JsonNode anulado = json(mockMvc.perform(post("/api/cobros/" + id + "/anular").header("Authorization", admin)
                .contentType("application/json").content("{\"motivo\":\"Lo cargó dos veces\"}")).andExpect(status().isOk()));
        assertThat(anulado.get("anulado").asBoolean()).isTrue();
        assertThat(saldo()).isEqualTo("10000");
        // Sigue en la cuenta corriente, marcado y con el motivo, sin cambiar el saldo.
        JsonNode fila = json(mockMvc.perform(get("/api/cuenta-corriente/" + clienteId).header("Authorization", admin)))
                .get("movimientos").get(0);
        assertThat(fila.get("anulado").asBoolean()).isTrue();
        assertThat(fila.get("motivoAnulacion").asText()).endsWith("Lo cargó dos veces");
        assertThat(fila.get("haber").decimalValue()).isEqualByComparingTo("6000");
        assertThat(fila.get("saldo").decimalValue()).isEqualByComparingTo("10000");
        mockMvc.perform(post("/api/cobros/" + id + "/anular").header("Authorization", admin)
                .contentType("application/json").content("{\"motivo\":\"otra vez\"}")).andExpect(status().isConflict());
    }

    @Test
    void seAnulaUnaParteDelCobroYElRestoSigueVigente() throws Exception {
        JsonNode cobro = cobrar("""
                {"tipo":"EFECTIVO","monto":4000},
                {"tipo":"TRANSFERENCIA","monto":3000,"cuentaDestinoId":%d}""".formatted(cuentaA), pedidoId);
        long id = cobro.get("id").asLong();
        long efectivo = 0, transferencia = 0;
        for (JsonNode m : cobro.get("medios")) {
            if (m.get("tipo").asText().equals("EFECTIVO")) efectivo = m.get("id").asLong(); else transferencia = m.get("id").asLong();
        }
        assertThat(saldo()).isEqualTo("3000");

        // El cliente transfirió a la cuenta equivocada: se anula solo la transferencia.
        JsonNode parcial = json(mockMvc.perform(post("/api/cobros/" + id + "/medios/" + transferencia + "/anular").header("Authorization", admin)
                .contentType("application/json").content("{\"motivo\":\"Cuenta equivocada\"}")).andExpect(status().isOk()));
        assertThat(parcial.get("anulado").asBoolean()).isFalse();
        assertThat(parcial.get("total").decimalValue()).isEqualByComparingTo("4000");
        assertThat(saldo()).isEqualTo("6000");
        mockMvc.perform(post("/api/cobros/" + id + "/medios/" + transferencia + "/anular").header("Authorization", admin)
                .contentType("application/json").content("{\"motivo\":\"otra vez\"}")).andExpect(status().isConflict());

        // En la cuenta corriente: el efectivo vigente y la transferencia anulada con su monto.
        JsonNode movimientos = json(mockMvc.perform(get("/api/cuenta-corriente/" + clienteId).header("Authorization", admin))).get("movimientos");
        JsonNode vigente = null, anulada = null;
        for (JsonNode m : movimientos) {
            if (m.get("tipo").asText().equals("COBRO")) { if (m.get("anulado").asBoolean()) anulada = m; else vigente = m; }
        }
        assertThat(vigente.get("haber").decimalValue()).isEqualByComparingTo("4000");
        assertThat(anulada.get("haber").decimalValue()).isEqualByComparingTo("3000");
        assertThat(anulada.get("descripcion").asText()).contains("MP Juan");
        assertThat(anulada.get("motivoAnulacion").asText()).contains("Cuenta equivocada");

        // Anular la última parte vigente anula el cobro entero.
        JsonNode entero = json(mockMvc.perform(post("/api/cobros/" + id + "/medios/" + efectivo + "/anular").header("Authorization", admin)
                .contentType("application/json").content("{\"motivo\":\"No pagó\"}")).andExpect(status().isOk()));
        assertThat(entero.get("anulado").asBoolean()).isTrue();
        assertThat(saldo()).isEqualTo("10000");
    }

    private String saldo() throws Exception {
        return json(mockMvc.perform(get("/api/cuenta-corriente/" + clienteId).header("Authorization", admin)))
                .get("saldo").get("saldo").decimalValue().stripTrailingZeros().toPlainString();
    }

    private JsonNode cobrar(String medios, Long pedido) throws Exception {
        return json(mockMvc.perform(post("/api/cobros").header("Authorization", admin).contentType("application/json")
                .content(body(medios, pedido))).andExpect(status().isCreated()));
    }

    private String body(String medios, Long pedido) {
        return "{\"clienteId\":%d,\"pedidoId\":%s,\"medios\":[%s]}".formatted(clienteId, pedido, medios);
    }

    private long crearCliente(String nombre) throws Exception {
        return json(mockMvc.perform(post("/api/clientes").header("Authorization", admin).contentType("application/json")
                .content("{\"nombre\":\"" + nombre + "\"}")).andExpect(status().isCreated())).get("id").asLong();
    }

    private long crearCuenta(String nombre) throws Exception {
        return json(mockMvc.perform(post("/api/cuentas-destino").header("Authorization", admin).contentType("application/json")
                .content("{\"nombre\":\"" + nombre + "\"}")).andExpect(status().isCreated())).get("id").asLong();
    }

    private String crearUsuario(String rol) throws Exception {
        String email = rol.toLowerCase() + "-c-" + sufijo + "@distribuidora.local";
        mockMvc.perform(post("/api/usuarios").header("Authorization", admin).contentType("application/json")
                        .content("{\"nombre\":\"U\",\"email\":\"%s\",\"password\":\"clave1234\",\"rol\":\"%s\"}".formatted(email, rol)))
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
