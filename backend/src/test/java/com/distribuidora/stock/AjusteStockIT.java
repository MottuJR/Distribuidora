package com.distribuidora.stock;

import com.distribuidora.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Los ajustes de stock dicen qué fueron: pérdidas y diferencias de conteo cuentan como gasto al costo; el resto no. */
class AjusteStockIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void lasPerdidasSeValuanAlCostoYLasCorreccionesNoCuentan() throws Exception {
        String admin = login("admin@distribuidora.local", "changeme123");
        String sufijo = UUID.randomUUID().toString().substring(0, 6);
        long proveedor = jdbc.queryForObject("INSERT INTO proveedores (nombre) VALUES (?) RETURNING id", Long.class, "Prov aj " + sufijo);
        long producto = jdbc.queryForObject("""
                INSERT INTO productos (proveedor_id, codigo_barras, nombre, nombre_proveedor, unidades_por_bulto, costo_unitario)
                VALUES (?, ?, 'Fideos', 'FIDEOS', 10, 500) RETURNING id""", Long.class, proveedor, "778" + sufijo);
        BigDecimal antes = perdidasDeHoy(admin);

        ajustar(admin, producto, 10, "STOCK_INICIAL").andExpect(status().isOk()); // ya estaba: no cuenta
        ajustar(admin, producto, -2, "PERDIDA").andExpect(status().isOk());      // 1000
        ajustar(admin, producto, -1, "FALTANTE").andExpect(status().isOk());     // 500
        ajustar(admin, producto, 1, "SOBRANTE").andExpect(status().isOk());      // -500
        ajustar(admin, producto, -1, "ERROR_CARGA").andExpect(status().isOk());  // no cuenta
        ajustar(admin, producto, 1, "PERDIDA").andExpect(status().isBadRequest());
        ajustar(admin, producto, -1, "STOCK_INICIAL").andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/stock/" + producto + "/ajuste").header("Authorization", admin).contentType("application/json")
                .content("{\"cantidad\":-1,\"motivo\":\"sin tipo\"}")).andExpect(status().isBadRequest());

        assertThat(perdidasDeHoy(admin).subtract(antes)).isEqualByComparingTo("1000");
        JsonNode movimientos = json(mockMvc.perform(get("/api/stock/" + producto + "/movimientos").header("Authorization", admin)));
        assertThat(movimientos).hasSize(5);
        assertThat(movimientos.get(0).get("tipoAjuste").asText()).isEqualTo("ERROR_CARGA");
        assertThat(movimientos.get(0).get("saldo").asInt()).isEqualTo(7);
    }

    private ResultActions ajustar(String token, long producto, int cantidad, String tipo) throws Exception {
        return mockMvc.perform(post("/api/stock/" + producto + "/ajuste").header("Authorization", token).contentType("application/json")
                .content("{\"cantidad\":%d,\"tipo\":\"%s\",\"motivo\":\"prueba\"}".formatted(cantidad, tipo)));
    }

    private BigDecimal perdidasDeHoy(String token) throws Exception {
        String hoy = LocalDate.now().toString();
        JsonNode reporte = json(mockMvc.perform(get("/api/reportes?desde=%s&hasta=%s".formatted(hoy, hoy)).header("Authorization", token))
                .andExpect(status().isOk()));
        for (JsonNode g : reporte.get("gastosPorCategoria")) {
            if (g.get("nombre").asText().equals("Pérdidas de mercadería")) return g.get("vendido").decimalValue();
        }
        return BigDecimal.ZERO;
    }

    private String login(String email, String password) throws Exception {
        return "Bearer " + json(mockMvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))).get("token").asText();
    }

    private JsonNode json(ResultActions acciones) throws Exception {
        return mapper.readTree(acciones.andReturn().getResponse().getContentAsString());
    }
}
