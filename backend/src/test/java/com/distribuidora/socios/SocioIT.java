package com.distribuidora.socios;

import com.distribuidora.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Socios: saldo con lo cobrado en sus cuentas, gastos pagados desde ellas y préstamos; los dueños no llevan saldo. */
class SocioIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper mapper = new ObjectMapper();
    private final String sufijo = UUID.randomUUID().toString().substring(0, 6);
    private final String hoy = LocalDate.now().toString();

    private String admin;
    private long clienteId;

    @BeforeEach
    void preparar() throws Exception {
        admin = login("admin@distribuidora.local", "changeme123");
        clienteId = json(mockMvc.perform(post("/api/clientes").header("Authorization", admin).contentType("application/json")
                .content("{\"nombre\":\"Cliente socio " + sufijo + "\"}")).andExpect(status().isCreated())).get("id").asLong();
    }

    @Test
    void elSaldoSumaLoCobradoEnSuCuentaYRestaGastosPrestamosYEntregas() throws Exception {
        long socio = crearSocio("Juan " + sufijo, false);
        long cuenta = crearCuenta("MP Juan " + sufijo, socio);
        assertThat(saldo(socio)).isEqualTo("0");

        // Un cliente le transfiere a su cuenta: la plata es nuestra y la tiene él.
        cobrar(cuenta, 3000);
        assertThat(saldo(socio)).isEqualTo("3000");

        // Un cobro anulado no cuenta, pero sigue a la vista en su cuenta como anulado.
        long anuladoId = cobrar(cuenta, 700);
        mockMvc.perform(post("/api/cobros/" + anuladoId + "/anular").header("Authorization", admin).contentType("application/json")
                .content("{\"motivo\":\"Error\"}")).andExpect(status().isOk());
        assertThat(saldo(socio)).isEqualTo("3000");
        JsonNode conAnulado = json(mockMvc.perform(get("/api/socios/" + socio + "/cuenta").header("Authorization", admin)));
        assertThat(conAnulado.get("movimientos").get(0).get("anulado").asBoolean()).isTrue();
        assertThat(conAnulado.get("movimientos").get(0).get("motivoAnulacion").asText()).isEqualTo("Error");

        // Pagó un gasto desde su cuenta: se descuenta solo.
        long categoria = json(mockMvc.perform(get("/api/categorias-gasto").header("Authorization", admin))).get(0).get("id").asLong();
        mockMvc.perform(post("/api/gastos").header("Authorization", admin).contentType("application/json").content(
                "{\"fecha\":\"%s\",\"categoriaId\":%d,\"descripcion\":\"Nafta\",\"monto\":500,\"medio\":\"TRANSFERENCIA\",\"cuentaId\":%d}"
                        .formatted(hoy, categoria, cuenta))).andExpect(status().isCreated());
        assertThat(saldo(socio)).isEqualTo("2500");

        JsonNode prestamo = movimiento(socio, "PRESTAMO", "EFECTIVO", "10000");
        assertThat(prestamo.get("socio").get("saldo").decimalValue()).isEqualByComparingTo("-7500"); // le debemos
        movimiento(socio, "DEVOLUCION", "TRANSFERENCIA", "2000");
        movimiento(socio, "ENTREGA_COBRADO", "EFECTIVO", "1000");
        assertThat(saldo(socio)).isEqualTo("-6500");

        JsonNode cuentaSocio = json(mockMvc.perform(get("/api/socios/" + socio + "/cuenta").header("Authorization", admin)));
        assertThat(cuentaSocio.get("movimientos")).hasSize(6);
        assertThat(cuentaSocio.get("socio").get("cuentas").get(0).asText()).isEqualTo("MP Juan " + sufijo);
        assertThat(cuentaSocio.get("socio").get("cobradoEnCuentas").decimalValue()).isEqualByComparingTo("3000");

        // Comprobante de la devolución por transferencia; al préstamo en efectivo no se le puede adjuntar.
        long devolucionId = 0, prestamoEfectivoId = 0;
        for (JsonNode m : cuentaSocio.get("movimientos")) {
            if (m.get("origen").asText().equals("DEVOLUCION")) devolucionId = m.get("movimientoId").asLong();
            if (m.get("origen").asText().equals("PRESTAMO")) prestamoEfectivoId = m.get("movimientoId").asLong();
        }
        MockMultipartFile archivo = new MockMultipartFile("archivo", "transf.png", "image/png", new byte[]{1, 2, 3});
        JsonNode conComprobante = json(mockMvc.perform(multipart("/api/socios/movimientos/" + devolucionId + "/comprobante").file(archivo)
                .header("Authorization", admin)).andExpect(status().isOk()));
        long comprobanteId = 0;
        for (JsonNode m : conComprobante.get("movimientos")) {
            if (m.get("movimientoId").asLong() == devolucionId) comprobanteId = m.get("comprobanteId").asLong();
        }
        assertThat(comprobanteId).isPositive();
        mockMvc.perform(get("/api/comprobantes/" + comprobanteId).header("Authorization", admin)).andExpect(status().isOk());
        mockMvc.perform(multipart("/api/socios/movimientos/" + prestamoEfectivoId + "/comprobante").file(archivo)
                .header("Authorization", admin)).andExpect(status().isBadRequest());

        // Anular el préstamo: deja de contar, pero queda a la vista.
        long prestamoId = 0;
        for (JsonNode m : cuentaSocio.get("movimientos")) {
            if (m.get("origen").asText().equals("PRESTAMO")) prestamoId = m.get("movimientoId").asLong();
        }
        JsonNode anulado = json(mockMvc.perform(post("/api/socios/movimientos/" + prestamoId + "/anular").header("Authorization", admin)
                .contentType("application/json").content("{\"motivo\":\"Era de otro socio\"}")).andExpect(status().isOk()));
        assertThat(anulado.get("socio").get("saldo").decimalValue()).isEqualByComparingTo("3500");
        assertThat(anulado.get("movimientos")).hasSize(6);
        mockMvc.perform(post("/api/socios/movimientos/" + prestamoId + "/anular").header("Authorization", admin)
                .contentType("application/json").content("{\"motivo\":\"otra vez\"}")).andExpect(status().isConflict());
    }

    @Test
    void unDuenoNoLlevaSaldoYSoloElDuenoVeLosSocios() throws Exception {
        long dueno = crearSocio("Dueño " + sufijo, true);
        cobrar(crearCuenta("Banco dueño " + sufijo, dueno), 1000);

        JsonNode cuenta = json(mockMvc.perform(get("/api/socios/" + dueno + "/cuenta").header("Authorization", admin)));
        assertThat(cuenta.get("socio").get("saldo").decimalValue()).isEqualByComparingTo("0");
        assertThat(cuenta.get("socio").get("cobradoEnCuentas").decimalValue()).isEqualByComparingTo("1000");
        mockMvc.perform(post("/api/socios/" + dueno + "/movimientos").header("Authorization", admin).contentType("application/json")
                .content(cuerpoMovimiento("PRESTAMO", "EFECTIVO", "100"))).andExpect(status().isBadRequest());

        String vendedor = crearUsuario("VENDEDOR");
        mockMvc.perform(get("/api/socios").header("Authorization", vendedor)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/socios/" + dueno + "/cuenta").header("Authorization", vendedor)).andExpect(status().isForbidden());
    }

    private long crearSocio(String nombre, boolean dueno) throws Exception {
        return json(mockMvc.perform(post("/api/socios").header("Authorization", admin).contentType("application/json")
                .content("{\"nombre\":\"%s\",\"esDueno\":%s}".formatted(nombre, dueno))).andExpect(status().isCreated())).get("id").asLong();
    }

    private long crearCuenta(String nombre, long socioId) throws Exception {
        return json(mockMvc.perform(post("/api/cuentas-destino").header("Authorization", admin).contentType("application/json")
                .content("{\"nombre\":\"%s\",\"socioId\":%d}".formatted(nombre, socioId))).andExpect(status().isCreated())).get("id").asLong();
    }

    private long cobrar(long cuentaId, int monto) throws Exception {
        return json(mockMvc.perform(post("/api/cobros").header("Authorization", admin).contentType("application/json").content(
                "{\"clienteId\":%d,\"pedidoId\":null,\"medios\":[{\"tipo\":\"TRANSFERENCIA\",\"monto\":%d,\"cuentaDestinoId\":%d}]}"
                        .formatted(clienteId, monto, cuentaId))).andExpect(status().isCreated())).get("id").asLong();
    }

    private JsonNode movimiento(long socioId, String tipo, String medio, String monto) throws Exception {
        return json(mockMvc.perform(post("/api/socios/" + socioId + "/movimientos").header("Authorization", admin)
                .contentType("application/json").content(cuerpoMovimiento(tipo, medio, monto))).andExpect(status().isCreated()));
    }

    private String cuerpoMovimiento(String tipo, String medio, String monto) {
        return "{\"fecha\":\"%s\",\"tipo\":\"%s\",\"medio\":\"%s\",\"monto\":%s}".formatted(hoy, tipo, medio, monto);
    }

    private String saldo(long socioId) throws Exception {
        for (JsonNode s : json(mockMvc.perform(get("/api/socios").header("Authorization", admin)))) {
            if (s.get("id").asLong() == socioId) return s.get("saldo").decimalValue().stripTrailingZeros().toPlainString();
        }
        throw new AssertionError("No está el socio " + socioId);
    }

    private String crearUsuario(String rol) throws Exception {
        String email = rol.toLowerCase() + "-s-" + sufijo + "@distribuidora.local";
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
