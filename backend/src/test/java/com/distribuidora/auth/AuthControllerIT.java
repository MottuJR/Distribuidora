package com.distribuidora.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.distribuidora.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import com.distribuidora.auth.jwt.JwtService;
import com.distribuidora.core.usuario.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerIT extends AbstractIntegrationTest {

    private static final String ADMIN_EMAIL = "admin@distribuidora.local";
    private static final String ADMIN_PASSWORD = "changeme123";

    @Autowired
    private MockMvc mockMvc;

    // Instancia propia y no la del contexto de Spring: desde Spring Boot 4 / Jackson 3, el
    // ObjectMapper que autoconfigura el framework es tools.jackson.databind.ObjectMapper, no
    // com.fasterxml.jackson.databind.ObjectMapper. Para parsear JSON en el test no hace falta
    // el bean de la app, alcanza con una instancia de Jackson 2 standalone.
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void loginConCredencialesValidasDevuelveToken() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(loginBody(ADMIN_EMAIL, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.usuario.email").value(ADMIN_EMAIL))
                .andExpect(jsonPath("$.usuario.rol").value("DUENO"));
    }

    @Test
    void loginConPasswordIncorrectaDevuelve401() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(loginBody(ADMIN_EMAIL, "password-incorrecta")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void endpointProtegidoSinTokenDevuelve401() throws Exception {
        mockMvc.perform(get("/api/usuarios"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void meConTokenValidoDevuelveUsuarioAutenticado() throws Exception {
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(loginBody(ADMIN_EMAIL, ADMIN_PASSWORD)))
                .andReturn().getResponse().getContentAsString();

        String token = objectMapper.readTree(response).get("token").asText();

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(ADMIN_EMAIL));
    }

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Value("${app.jwt.secret}")
    private String secret;

    @Test
    void tokenRecienEmitidoNoSeRenueva() throws Exception {
        String token = new JwtService(secret, 720).generarToken(usuarioRepository.findByEmail(ADMIN_EMAIL).orElseThrow());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("X-Token-Renovado"));
    }

    @Test
    void tokenPorVencerSeRenuevaSolo() throws Exception {
        // Le quedan 2 minutos de 720: el backend manda uno nuevo, que también sirve.
        String token = new JwtService(secret, 2).generarToken(usuarioRepository.findByEmail(ADMIN_EMAIL).orElseThrow());
        String nuevo = mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Token-Renovado"))
                .andReturn().getResponse().getHeader("X-Token-Renovado");
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + nuevo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(ADMIN_EMAIL));
    }

    @Test
    void tokenInvalidoDevuelve401() throws Exception {
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer no-es-un-token"))
                .andExpect(status().isUnauthorized());
    }

    private String loginBody(String email, String password) throws Exception {
        return objectMapper.writeValueAsString(new LoginBody(email, password));
    }

    private record LoginBody(String email, String password) {
    }
}
