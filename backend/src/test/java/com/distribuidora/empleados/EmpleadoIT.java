package com.distribuidora.empleados;

import com.distribuidora.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lo que sacan los empleados del depósito: se descuenta al pagarles, se bonifica o se anula; y su cuenta. */
class EmpleadoIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void consumosDelDepositoSeDescuentanEnElSueldoOSeBonifican() throws Exception {
        String admin = login("admin@distribuidora.local", "changeme123");
        String sufijo = UUID.randomUUID().toString().substring(0, 6);
        String email = "juan-" + sufijo + "@distribuidora.local";
        long juan = json(mockMvc.perform(post("/api/usuarios").header("Authorization", admin).contentType("application/json")
                        .content("{\"nombre\":\"Juan\",\"email\":\"%s\",\"password\":\"clave1234\",\"rol\":\"DEPOSITO\"}".formatted(email)))
                .andExpect(status().isCreated())).get("id").asLong();
        String tokenJuan = login(email, "clave1234");

        long proveedor = jdbc.queryForObject("INSERT INTO proveedores (nombre) VALUES (?) RETURNING id", Long.class, "Prov emp " + sufijo);
        long producto = jdbc.queryForObject("""
                INSERT INTO productos (proveedor_id, codigo_barras, nombre, nombre_proveedor, unidades_por_bulto, costo_unitario)
                VALUES (?, ?, 'Yerba 1kg', 'YERBA 1KG', 10, 500) RETURNING id""", Long.class, proveedor, "779" + sufijo);
        mockMvc.perform(post("/api/stock/" + producto + "/ajuste").header("Authorization", admin).contentType("application/json")
                .content("{\"cantidad\":10,\"tipo\":\"STOCK_INICIAL\",\"motivo\":\"Conteo\"}")).andExpect(status().isOk());

        // Sacan del depósito: al costo (margen 0). El depósito puede registrar.
        long c1 = consumo(tokenJuan, juan, producto, 2, "1000");
        long c2 = consumo(admin, juan, producto, 1, "500");
        long c3 = consumo(admin, juan, producto, 1, "500");
        mockMvc.perform(post("/api/empleados/" + juan + "/consumos").header("Authorization", admin).contentType("application/json")
                .content("{\"productoId\":%d,\"cantidad\":20}".formatted(producto))).andExpect(status().isBadRequest());
        assertThat(cantidadEnStock(admin, producto)).isEqualTo(6);

        // Con margen se cobra más que el costo.
        mockMvc.perform(put("/api/empleados/" + juan + "/margen").header("Authorization", admin).contentType("application/json")
                .content("{\"margen\":10}")).andExpect(status().isOk());
        long c4 = consumo(admin, juan, producto, 2, "1100");

        // Anular devuelve la mercadería; bonificar cuenta como gasto (al costo).
        mockMvc.perform(post("/api/consumos/" + c3 + "/anular").header("Authorization", admin).contentType("application/json")
                .content("{\"motivo\":\"Lo devolvió\"}")).andExpect(status().isOk());
        assertThat(cantidadEnStock(admin, producto)).isEqualTo(5);
        mockMvc.perform(post("/api/consumos/" + c2 + "/bonificar").header("Authorization", tokenJuan).contentType("application/json")
                .content("{}")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/consumos/" + c2 + "/bonificar").header("Authorization", admin).contentType("application/json")
                .content("{\"motivo\":\"Regalo\"}")).andExpect(status().isOk());
        String hoy = LocalDate.now().toString();
        JsonNode reporte = json(mockMvc.perform(get("/api/reportes?desde=%s&hasta=%s".formatted(hoy, hoy)).header("Authorization", admin)));
        boolean bonificado = false;
        for (JsonNode g : reporte.get("gastosPorCategoria")) {
            if (g.get("nombre").asText().equals("Consumos bonificados")) {
                bonificado = g.get("vendido").decimalValue().compareTo(new java.math.BigDecimal("500")) == 0;
            }
        }
        assertThat(bonificado).isTrue();

        // Pagar el sueldo descontando lo que debe.
        long sueldos = 0;
        for (JsonNode c : json(mockMvc.perform(get("/api/categorias-gasto").header("Authorization", admin)))) {
            if (c.get("esSueldo").asBoolean()) sueldos = c.get("id").asLong();
        }
        mockMvc.perform(post("/api/gastos").header("Authorization", admin).contentType("application/json")
                .content(pago(sueldos, "null", "null", "[]"))).andExpect(status().isBadRequest());
        JsonNode pago = json(mockMvc.perform(post("/api/gastos").header("Authorization", admin).contentType("application/json")
                .content(pago(sueldos, String.valueOf(juan), "\"SUELDO\"", "[%d,%d]".formatted(c1, c4))))
                .andExpect(status().isCreated()));
        assertThat(pago.get("descuentoConsumos").decimalValue()).isEqualByComparingTo("2100");
        assertThat(pago.get("enMano").decimalValue()).isEqualByComparingTo("297900");
        // No se descuenta dos veces.
        mockMvc.perform(post("/api/gastos").header("Authorization", admin).contentType("application/json")
                .content(pago(sueldos, String.valueOf(juan), "\"ADELANTO\"", "[%d]".formatted(c1))))
                .andExpect(status().isConflict());

        // El empleado ve su cuenta.
        JsonNode cuenta = json(mockMvc.perform(get("/api/mi-cuenta").header("Authorization", tokenJuan)).andExpect(status().isOk()));
        assertThat(cuenta.get("pagos")).hasSize(1);
        assertThat(cuenta.get("consumos")).hasSize(4);
        assertThat(cuenta.get("empleado").get("totalPendiente").decimalValue()).isEqualByComparingTo("0");
        assertThat(cuenta.get("pagadoEsteMes").decimalValue()).isEqualByComparingTo("300000");
        mockMvc.perform(get("/api/empleados/" + juan + "/cuenta").header("Authorization", tokenJuan)).andExpect(status().isForbidden());

        // Si se anula el pago, lo descontado vuelve a deberse.
        mockMvc.perform(post("/api/gastos/" + pago.get("id").asLong() + "/anular").header("Authorization", admin)
                .contentType("application/json").content("{\"motivo\":\"Error\"}")).andExpect(status().isOk());
        cuenta = json(mockMvc.perform(get("/api/empleados/" + juan + "/cuenta").header("Authorization", admin)));
        assertThat(cuenta.get("empleado").get("totalPendiente").decimalValue()).isEqualByComparingTo("2100");
        assertThat(cuenta.get("empleado").get("consumosPendientes").asLong()).isEqualTo(2);

        JsonNode movimientos = json(mockMvc.perform(get("/api/stock/" + producto + "/movimientos").header("Authorization", admin)));
        assertThat(movimientos).hasSize(6); // ajuste, 4 consumos, anulación

        // El depósito no ve compras, listas, proveedores, productos ni costos.
        for (String url : List.of("/api/compras", "/api/listas", "/api/proveedores", "/api/productos", "/api/configuracion",
                "/api/cobros?desde=2025-01-01&hasta=2025-01-31")) {
            mockMvc.perform(get(url).header("Authorization", tokenJuan)).andExpect(status().isForbidden());
        }
        for (JsonNode s : json(mockMvc.perform(get("/api/stock").header("Authorization", tokenJuan)).andExpect(status().isOk()))) {
            assertThat(s.get("costoUnitario").isNull()).isTrue();
        }
        for (JsonNode e : json(mockMvc.perform(get("/api/empleados").header("Authorization", tokenJuan)))) {
            assertThat(e.get("totalPendiente").decimalValue()).isEqualByComparingTo("0");
        }
    }

    @Test
    void elVendedorSeAnotaLoQueSacaDelDepositoSoloASuNombre() throws Exception {
        String admin = login("admin@distribuidora.local", "changeme123");
        String sufijo = UUID.randomUUID().toString().substring(0, 6);
        String email = "vend-" + sufijo + "@distribuidora.local";
        long vendedor = json(mockMvc.perform(post("/api/usuarios").header("Authorization", admin).contentType("application/json")
                        .content("{\"nombre\":\"Vend\",\"email\":\"%s\",\"password\":\"clave1234\",\"rol\":\"VENDEDOR\"}".formatted(email)))
                .andExpect(status().isCreated())).get("id").asLong();
        String token = login(email, "clave1234");
        long proveedor = jdbc.queryForObject("INSERT INTO proveedores (nombre) VALUES (?) RETURNING id", Long.class, "Prov vend " + sufijo);
        long producto = jdbc.queryForObject("""
                INSERT INTO productos (proveedor_id, codigo_barras, nombre, nombre_proveedor, unidades_por_bulto, costo_unitario)
                VALUES (?, ?, 'Galletitas', 'GALLETITAS', 10, 300) RETURNING id""", Long.class, proveedor, "777" + sufijo);
        mockMvc.perform(post("/api/stock/" + producto + "/ajuste").header("Authorization", admin).contentType("application/json")
                .content("{\"cantidad\":5,\"tipo\":\"STOCK_INICIAL\",\"motivo\":\"Conteo\"}")).andExpect(status().isOk());

        // Ve lo que le sale (margen 0 en los tests: al costo) y se lo anota.
        JsonNode deposito = json(mockMvc.perform(get("/api/mi-cuenta/deposito").header("Authorization", token)).andExpect(status().isOk()));
        JsonNode galletitas = null;
        for (JsonNode d : deposito) if (d.get("productoId").asLong() == producto) galletitas = d;
        assertThat(galletitas.get("precioUnitario").decimalValue()).isEqualByComparingTo("300");
        mockMvc.perform(post("/api/mi-cuenta/consumos").header("Authorization", token).contentType("application/json")
                .content("{\"productoId\":%d,\"cantidad\":2}".formatted(producto))).andExpect(status().isCreated());
        assertThat(cantidadEnStock(admin, producto)).isEqualTo(3);
        JsonNode cuenta = json(mockMvc.perform(get("/api/mi-cuenta").header("Authorization", token)));
        assertThat(cuenta.get("consumos")).hasSize(1);
        assertThat(cuenta.get("consumos").get(0).get("total").decimalValue()).isEqualByComparingTo("600");

        // No puede anotarle a otro ni más de lo que hay.
        mockMvc.perform(post("/api/empleados/" + vendedor + "/consumos").header("Authorization", token).contentType("application/json")
                .content("{\"productoId\":%d,\"cantidad\":1}".formatted(producto))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/mi-cuenta/consumos").header("Authorization", token).contentType("application/json")
                .content("{\"productoId\":%d,\"cantidad\":9}".formatted(producto))).andExpect(status().isBadRequest());
    }

    private long consumo(String token, long empleado, long producto, int cantidad, String total) throws Exception {
        JsonNode c = json(mockMvc.perform(post("/api/empleados/" + empleado + "/consumos").header("Authorization", token)
                .contentType("application/json").content("{\"productoId\":%d,\"cantidad\":%d}".formatted(producto, cantidad)))
                .andExpect(status().isCreated()));
        assertThat(c.get("total").decimalValue()).isEqualByComparingTo(total);
        return c.get("id").asLong();
    }

    private int cantidadEnStock(String token, long producto) throws Exception {
        for (JsonNode s : json(mockMvc.perform(get("/api/stock").header("Authorization", token)))) {
            if (s.get("productoId").asLong() == producto) return s.get("cantidad").asInt();
        }
        return -1;
    }

    private static String pago(long categoria, String empleado, String tipo, String consumos) {
        return """
                {"fecha":"%s","categoriaId":%d,"descripcion":"Sueldo","monto":300000,"medio":"EFECTIVO",
                 "empleadoId":%s,"tipoPago":%s,"consumoIds":%s}""".formatted(LocalDate.now(), categoria, empleado, tipo, consumos);
    }

    private String login(String email, String password) throws Exception {
        return "Bearer " + json(mockMvc.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))).get("token").asText();
    }

    private JsonNode json(ResultActions acciones) throws Exception {
        return mapper.readTree(acciones.andReturn().getResponse().getContentAsString());
    }
}
