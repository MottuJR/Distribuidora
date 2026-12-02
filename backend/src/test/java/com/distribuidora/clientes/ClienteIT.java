package com.distribuidora.clientes;

import com.distribuidora.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ClienteIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper mapper = new ObjectMapper();
    private final String sufijo = UUID.randomUUID().toString().substring(0, 6);

    private String login(String email) throws Exception {
        String r = mockMvc.perform(post("/api/auth/login").contentType("application/json")
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email,
                                email.startsWith("admin") ? "changeme123" : "clave1234")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + mapper.readTree(r).get("token").asText();
    }

    private String crearUsuario(String admin, String rol) throws Exception {
        String email = rol.toLowerCase() + "-" + sufijo + "@distribuidora.local";
        mockMvc.perform(post("/api/usuarios").header("Authorization", admin).contentType("application/json")
                        .content("{\"nombre\":\"U\",\"email\":\"%s\",\"password\":\"clave1234\",\"rol\":\"%s\"}".formatted(email, rol)))
                .andExpect(status().isCreated());
        return login(email);
    }

    @Test
    void soloElNombreEsObligatorioYElVendedorPuedeCargarClientes() throws Exception {
        String admin = login("admin@distribuidora.local");
        String vendedor = crearUsuario(admin, "VENDEDOR");
        String deposito = crearUsuario(admin, "DEPOSITO");

        String r = mockMvc.perform(post("/api/clientes").header("Authorization", vendedor).contentType("application/json")
                        .content("{\"nombre\":\"Almacén Don Pepe " + sufijo + "\",\"telefono\":\"  \"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        JsonNode cliente = mapper.readTree(r);
        assertThat(cliente.get("telefono").isNull()).isTrue();

        mockMvc.perform(post("/api/clientes").header("Authorization", vendedor).contentType("application/json")
                .content("{\"nombre\":\" \"}")).andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/clientes/" + cliente.get("id").asLong()).header("Authorization", deposito)
                .contentType("application/json").content("{\"nombre\":\"X\"}")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/clientes").header("Authorization", deposito)).andExpect(status().isOk());
    }
}
