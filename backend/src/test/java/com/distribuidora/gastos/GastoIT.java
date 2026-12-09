package com.distribuidora.gastos;

import com.distribuidora.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

/** Cargar, editar y anular gastos; se restan de la ganancia en el reporte. */
class GastoIT extends AbstractIntegrationTest {

    private static final String DIA = "2025-03-10";

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void losGastosSeCarganSeAnulanYRestanEnElReporte() throws Exception {
        String admin = login("admin@distribuidora.local", "changeme123");
        long combustible = 0;
        for (JsonNode c : json(mockMvc.perform(get("/api/categorias-gasto").header("Authorization", admin)))) {
            if (c.get("nombre").asText().equals("Combustible")) combustible = c.get("id").asLong();
        }
        assertThat(combustible).isPositive();

        long nafta = crear(admin, combustible, "Nafta camioneta", "15000.50");
        long otra = crear(admin, combustible, "Gasoil", "8000");
        // Editar el monto.
        mockMvc.perform(put("/api/gastos/" + otra).header("Authorization", admin).contentType("application/json")
                        .content(cuerpo(combustible, "Gasoil", "9000")))
                .andExpect(status().isOk());

        JsonNode reporte = json(mockMvc.perform(get("/api/reportes?desde=%s&hasta=%s".formatted(DIA, DIA)).header("Authorization", admin)));
        assertThat(reporte.get("totales").get("gastos").decimalValue()).isEqualByComparingTo("24000.50");
        assertThat(reporte.get("totales").get("neto").decimalValue())
                .isEqualByComparingTo(reporte.get("totales").get("ganancia").decimalValue().subtract(new java.math.BigDecimal("24000.50")));
        assertThat(reporte.get("gastosPorCategoria").get(0).get("nombre").asText()).isEqualTo("Combustible");

        // Anulado deja de contar y no se puede editar.
        mockMvc.perform(post("/api/gastos/" + nafta + "/anular").header("Authorization", admin).contentType("application/json")
                .content("{\"motivo\":\"Cargado dos veces\"}")).andExpect(status().isOk());
        mockMvc.perform(put("/api/gastos/" + nafta).header("Authorization", admin).contentType("application/json")
                .content(cuerpo(combustible, "Nafta", "1"))).andExpect(status().isConflict());
        reporte = json(mockMvc.perform(get("/api/reportes?desde=%s&hasta=%s".formatted(DIA, DIA)).header("Authorization", admin)));
        assertThat(reporte.get("totales").get("gastos").decimalValue()).isEqualByComparingTo("9000");
        assertThat(json(mockMvc.perform(get("/api/gastos?desde=%s&hasta=%s".formatted(DIA, DIA)).header("Authorization", admin))))
                .hasSize(2);

        // El vendedor no ve ni carga gastos.
        String email = "v-gasto-" + UUID.randomUUID().toString().substring(0, 6) + "@distribuidora.local";
        mockMvc.perform(post("/api/usuarios").header("Authorization", admin).contentType("application/json")
                        .content("{\"nombre\":\"V\",\"email\":\"%s\",\"password\":\"clave1234\",\"rol\":\"VENDEDOR\"}".formatted(email)))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/gastos?desde=%s&hasta=%s".formatted(DIA, DIA)).header("Authorization", login(email, "clave1234")))
                .andExpect(status().isForbidden());
    }

    @Test
    void losPagosPorTransferenciaLlevanComprobante() throws Exception {
        String admin = login("admin@distribuidora.local", "changeme123");
        long categoria = json(mockMvc.perform(get("/api/categorias-gasto").header("Authorization", admin))).get(0).get("id").asLong();
        String transferencia = "{\"fecha\":\"2025-03-11\",\"categoriaId\":%d,\"descripcion\":\"Alquiler\",\"monto\":1000,\"medio\":\"TRANSFERENCIA\"}"
                .formatted(categoria);
        long gasto = json(mockMvc.perform(post("/api/gastos").header("Authorization", admin).contentType("application/json")
                .content(transferencia)).andExpect(status().isCreated())).get("id").asLong();
        MockMultipartFile archivo = new MockMultipartFile("archivo", "transf.png", "image/png", new byte[]{1, 2, 3});
        JsonNode conComprobante = json(mockMvc.perform(multipart("/api/gastos/" + gasto + "/comprobante").file(archivo)
                .header("Authorization", admin)).andExpect(status().isOk()));
        long comprobanteId = conComprobante.get("comprobanteId").asLong();
        assertThat(comprobanteId).isPositive();
        mockMvc.perform(get("/api/comprobantes/" + comprobanteId).header("Authorization", admin)).andExpect(status().isOk());

        // Pasarlo a efectivo le saca el comprobante; en efectivo no se puede adjuntar.
        mockMvc.perform(put("/api/gastos/" + gasto).header("Authorization", admin).contentType("application/json")
                .content(transferencia.replace("TRANSFERENCIA", "EFECTIVO"))).andExpect(status().isOk());
        assertThat(json(mockMvc.perform(get("/api/gastos?desde=2025-03-11&hasta=2025-03-11").header("Authorization", admin)))
                .get(0).get("comprobanteId").isNull()).isTrue();
        mockMvc.perform(multipart("/api/gastos/" + gasto + "/comprobante").file(archivo).header("Authorization", admin))
                .andExpect(status().isBadRequest());
    }

    private long crear(String token, long categoriaId, String descripcion, String monto) throws Exception {
        return json(mockMvc.perform(post("/api/gastos").header("Authorization", token).contentType("application/json")
                .content(cuerpo(categoriaId, descripcion, monto))).andExpect(status().isCreated())).get("id").asLong();
    }

    private static String cuerpo(long categoriaId, String descripcion, String monto) {
        return "{\"fecha\":\"%s\",\"categoriaId\":%d,\"descripcion\":\"%s\",\"monto\":%s,\"medio\":\"EFECTIVO\"}"
                .formatted(DIA, categoriaId, descripcion, monto);
    }

    private String login(String email, String password) throws Exception {
        return "Bearer " + json(mockMvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))).get("token").asText();
    }

    private JsonNode json(ResultActions acciones) throws Exception {
        return mapper.readTree(acciones.andReturn().getResponse().getContentAsString());
    }
}
