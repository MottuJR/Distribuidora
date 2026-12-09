package com.distribuidora.listas;

import com.distribuidora.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Flujo completo de listas semanales contra Postgres real: importar, ver el catálogo de la semana,
 * importar la lista de la semana siguiente (con cambios) y retirar.
 */
class ListaFlujoIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper mapper = new ObjectMapper();
    // La base no se resetea entre tests: códigos y nombres únicos por corrida.
    private final String sufijo = UUID.randomUUID().toString().substring(0, 6);
    private String token;

    @BeforeEach
    void login() throws Exception {
        String r = mockMvc.perform(post("/api/auth/login").contentType("application/json")
                        .content("{\"email\":\"admin@distribuidora.local\",\"password\":\"changeme123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        token = mapper.readTree(r).get("token").asText();
    }

    @Test
    void importarLaListaDeLaSemanaSiguienteDetectaCambiosYRetiraLaAnterior() throws Exception {
        long proveedorId = crearProveedor("Mayorista " + sufijo);

        byte[] semana1 = ExcelDePrueba.lista(
                new Object[]{"A" + sufijo, "YERBA X 1KG", "1 KG", 10, 3000},
                new Object[]{"B" + sufijo, "ACEITE Y 900", "900 cc", 12, 2000},
                new Object[]{"C" + sufijo, "ARROZ Z", "1 KG", 10, 900});

        JsonNode previa1 = json(mockMvc.perform(autenticado(multipart("/api/listas/previsualizar")
                        .file(archivo(semana1)).param("proveedorId", String.valueOf(proveedorId))))
                .andExpect(status().isOk()));
        assertThat(previa1.get("nuevos")).hasSize(3);
        assertThat(previa1.get("reemplazaListaId").isNull()).isTrue();

        JsonNode resultado1 = confirmar(proveedorId, semana1);
        assertThat(resultado1.get("nuevos").asInt()).isEqualTo(3);
        long lista1 = resultado1.get("lista").get("id").asLong();

        // Renombramos un producto (nuestro nombre) y lo marcamos revisado.
        JsonNode aceite = buscarEnSemana("B" + sufijo);
        assertThat(aceite.get("estadoRevision").asText()).isEqualTo("A_REVISAR");
        assertThat(aceite.get("costoBulto").decimalValue()).isEqualByComparingTo("24000");
        mockMvc.perform(autenticado(put("/api/productos/" + aceite.get("productoId").asLong()))
                        .contentType("application/json")
                        .content("{\"nombre\":\"Aceite Y 900cc\",\"presentacion\":\"900 cc\",\"unidadesPorBulto\":12,\"revisado\":true}"))
                .andExpect(status().isOk());

        // Semana 2: sube la yerba, el aceite viene con otro nombre, no viene el arroz y entra uno nuevo.
        byte[] semana2 = ExcelDePrueba.lista(
                new Object[]{"A" + sufijo, "YERBA X 1KG", "1 KG", 10, 3300},
                new Object[]{"B" + sufijo, "ACEITE Y GIRASOL 900", "900 cc", 12, 2000},
                new Object[]{"D" + sufijo, "FIDEOS W", "500 g", 20, 700});

        JsonNode previa2 = json(mockMvc.perform(autenticado(multipart("/api/listas/previsualizar")
                        .file(archivo(semana2)).param("proveedorId", String.valueOf(proveedorId))))
                .andExpect(status().isOk()));
        assertThat(codigos(previa2.get("nuevos"))).containsExactly("D" + sufijo);
        assertThat(codigos(previa2.get("cambiosPrecio"))).containsExactly("A" + sufijo);
        assertThat(codigos(previa2.get("cambiosNombre"))).containsExactly("B" + sufijo);
        assertThat(previa2.get("noVienen")).hasSize(1);
        assertThat(previa2.get("noVienen").get(0).get("codigoBarras").asText()).isEqualTo("C" + sufijo);
        assertThat(previa2.get("reemplazaListaId").asLong()).isEqualTo(lista1);

        JsonNode resultado2 = confirmar(proveedorId, semana2);
        assertThat(resultado2.get("listaRetiradaId").asLong()).isEqualTo(lista1);

        // El catálogo de la semana ya no ofrece el arroz, y el aceite conserva nuestro nombre.
        assertThat(buscarEnSemana("C" + sufijo)).isNull();
        JsonNode aceite2 = buscarEnSemana("B" + sufijo);
        assertThat(aceite2.get("nombre").asText()).isEqualTo("Aceite Y 900cc");
        assertThat(aceite2.get("estadoRevision").asText()).isEqualTo("REVISADO");
        assertThat(buscarEnSemana("A" + sufijo).get("costoUnitario").decimalValue()).isEqualByComparingTo("3300");

        // Historial de costos de la yerba: las dos listas.
        long yerbaId = buscarEnSemana("A" + sufijo).get("productoId").asLong();
        JsonNode historial = json(mockMvc.perform(autenticado(get("/api/productos/" + yerbaId + "/historial-costos")))
                .andExpect(status().isOk()));
        assertThat(historial).hasSize(2);

        // Retirar la lista vigente: deja de ofrecerse, y retirarla de nuevo es un conflicto.
        long lista2 = resultado2.get("lista").get("id").asLong();
        mockMvc.perform(autenticado(post("/api/listas/" + lista2 + "/retirar"))).andExpect(status().isOk());
        assertThat(buscarEnSemana("A" + sufijo)).isNull();
        mockMvc.perform(autenticado(post("/api/listas/" + lista2 + "/retirar"))).andExpect(status().isConflict());
    }

    @Test
    void elMismoCodigoEnDosProveedoresSonDosProductosYSeComparan() throws Exception {
        long p1 = crearProveedor("Barato " + sufijo);
        long p2 = crearProveedor("Caro " + sufijo);
        String codigo = "E" + sufijo;
        confirmar(p1, ExcelDePrueba.lista(new Object[]{codigo, "GALLETITAS", "200 g", 24, 500}));
        confirmar(p2, ExcelDePrueba.lista(new Object[]{codigo, "GALLETITAS", "200 g", 24, 550}));

        List<JsonNode> ofertas = new ArrayList<>();
        semana().forEach(i -> {
            if (i.get("codigoBarras").asText().equals(codigo)) {
                ofertas.add(i);
            }
        });
        assertThat(ofertas).hasSize(2);
        assertThat(ofertas).allSatisfy(o -> {
            assertThat(o.get("proveedoresConMismoCodigo").asInt()).isEqualTo(2);
            assertThat(o.get("mejorCostoUnitario").decimalValue()).isEqualByComparingTo("500");
        });
        assertThat(ofertas.get(0).get("productoId").asLong()).isNotEqualTo(ofertas.get(1).get("productoId").asLong());
    }

    @Test
    void elPrecioDeVentaUsaElMargenDelProductoDeLaCategoriaODelGeneral() throws Exception {
        long proveedorId = crearProveedor("Precios " + sufijo);
        confirmar(proveedorId, ExcelDePrueba.lista(
                new Object[]{"G" + sufijo, "SIN NADA", "1 u", 10, 100},
                new Object[]{"H" + sufijo, "CON CATEGORIA", "1 u", 10, 100},
                new Object[]{"I" + sufijo, "CON MARGEN PROPIO", "1 u", 10, 100}));
        long categoriaId = json(mockMvc.perform(autenticado(post("/api/categorias")).contentType("application/json")
                        .content("{\"nombre\":\"Cat " + sufijo + "\",\"margenPorcentaje\":20}"))
                .andExpect(status().isCreated())).get("id").asLong();
        editar(buscarEnSemana("H" + sufijo).get("productoId").asLong(), "CON CATEGORIA", categoriaId, null);
        editar(buscarEnSemana("I" + sufijo).get("productoId").asLong(), "CON MARGEN PROPIO", categoriaId, "12.5");

        mockMvc.perform(autenticado(put("/api/configuracion")).contentType("application/json")
                .content("{\"margenGeneral\":30}")).andExpect(status().isOk());
        try {
            JsonNode general = buscarEnSemana("G" + sufijo);
            assertThat(general.get("origenMargen").asText()).isEqualTo("GENERAL");
            assertThat(general.get("precioUnitario").decimalValue()).isEqualByComparingTo("130");
            assertThat(general.get("precioBulto").decimalValue()).isEqualByComparingTo("1300");
            assertThat(buscarEnSemana("H" + sufijo).get("precioUnitario").decimalValue()).isEqualByComparingTo("120");
            assertThat(buscarEnSemana("I" + sufijo).get("precioUnitario").decimalValue()).isEqualByComparingTo("112.50");
        } finally {
            mockMvc.perform(autenticado(put("/api/configuracion")).contentType("application/json")
                    .content("{\"margenGeneral\":0}")).andExpect(status().isOk());
        }
    }

    @Test
    void unVendedorNoPuedeImportarListas() throws Exception {
        mockMvc.perform(autenticado(post("/api/usuarios")).contentType("application/json")
                        .content("{\"nombre\":\"V\",\"email\":\"v-%s@distribuidora.local\",\"password\":\"clave1234\",\"rol\":\"VENDEDOR\"}"
                                .formatted(sufijo)))
                .andExpect(status().isCreated());
        String r = mockMvc.perform(post("/api/auth/login").contentType("application/json")
                        .content("{\"email\":\"v-%s@distribuidora.local\",\"password\":\"clave1234\"}".formatted(sufijo)))
                .andReturn().getResponse().getContentAsString();
        String tokenVendedor = mapper.readTree(r).get("token").asText();

        mockMvc.perform(multipart("/api/listas").file(archivo(ExcelDePrueba.lista(new Object[]{"1", "X", "", 1, 1})))
                        .param("proveedorId", "1").header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isForbidden());
        String semanaVendedor = mockMvc.perform(get("/api/semana").header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        for (JsonNode item : mapper.readTree(semanaVendedor)) {
            assertThat(item.get("precioUnitario").isNull()).isFalse();
            assertThat(item.get("costoUnitario").isNull()).as("el vendedor no ve costos").isTrue();
            assertThat(item.get("margenPorcentaje").isNull()).isTrue();
        }
        mockMvc.perform(put("/api/configuracion").header("Authorization", "Bearer " + tokenVendedor)
                        .contentType("application/json").content("{\"margenGeneral\":50}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void laListaEnPdfSeConfirmaUnaVezYLasSemanasSiguientesSeRecuerda() throws Exception {
        long proveedorId = crearProveedor("Baggio " + sufijo);
        JsonNode r1 = importarPdf(proveedorId, listaPdf("00581  CHOCOLATADA BAGGIO 8 X 1 LT    16948,40",
                "01645  FILLS CLASICA 90 GRS CAJ X 18 UN    1130,88"));
        assertThat(r1.get("aConfirmar").asInt()).isEqualTo(2);
        long listaId = r1.get("lista").get("id").asLong();
        assertThat(deProveedorEnSemana(proveedorId)).isEmpty(); // a confirmar: no se venden

        JsonNode items = json(mockMvc.perform(autenticado(get("/api/listas/" + listaId + "/items"))).andExpect(status().isOk()));
        long choco = 0, fills = 0;
        for (JsonNode i : items) {
            assertThat(i.get("aConfirmar").asBoolean()).isTrue();
            if (i.get("codigoBarras").asText().equals("00581")) choco = i.get("itemId").asLong();
            if (i.get("codigoBarras").asText().equals("01645")) fills = i.get("itemId").asLong();
        }
        mockMvc.perform(autenticado(put("/api/listas/" + listaId + "/formato")).contentType("application/json")
                        .content("{\"items\":[{\"itemId\":%d,\"unidadesPorBulto\":8,\"precioPorBulto\":true},{\"itemId\":%d,\"unidadesPorBulto\":18,\"precioPorBulto\":false}]}"
                                .formatted(choco, fills)))
                .andExpect(status().isOk());
        List<JsonNode> enVenta = deProveedorEnSemana(proveedorId);
        assertThat(enVenta).hasSize(2);
        for (JsonNode i : enVenta) {
            if (i.get("codigoBarras").asText().equals("00581")) {
                assertThat(i.get("costoUnitario").decimalValue()).isEqualByComparingTo("2118.55");
                assertThat(i.get("unidadesPorBulto").asInt()).isEqualTo(8);
            } else {
                assertThat(i.get("costoUnitario").decimalValue()).isEqualByComparingTo("1130.88");
            }
        }

        // Ya confirmado y en un pedido (1 caja): se corrige desde Productos (la caja trae 6). El pedido mantiene
        // la caja y pasa a 6 u. con el costo y el precio nuevos.
        long clienteId = json(mockMvc.perform(autenticado(post("/api/clientes")).contentType("application/json")
                .content("{\"nombre\":\"Cliente " + sufijo + "\"}"))).get("id").asLong();
        long pedidoId = json(mockMvc.perform(autenticado(post("/api/pedidos")).contentType("application/json")
                .content("{\"clienteId\":%d,\"items\":[{\"itemListaId\":%d,\"bultos\":1,\"unidades\":0}]}".formatted(clienteId, choco)))
                .andExpect(status().isCreated())).get("id").asLong();
        long chocoProducto = 0;
        for (JsonNode i : deProveedorEnSemana(proveedorId)) if (i.get("codigoBarras").asText().equals("00581")) chocoProducto = i.get("productoId").asLong();
        JsonNode producto = json(mockMvc.perform(autenticado(put("/api/productos/" + chocoProducto)).contentType("application/json")
                .content("{\"nombre\":\"CHOCOLATADA\",\"unidadesPorBulto\":6,\"revisado\":true,\"precioPorBulto\":true}"))
                .andExpect(status().isOk()));
        assertThat(producto.get("unidadesPorBulto").asInt()).isEqualTo(6);
        assertThat(producto.get("costoUnitario").decimalValue()).isEqualByComparingTo("2824.7333");
        JsonNode linea = json(mockMvc.perform(autenticado(get("/api/pedidos/" + pedidoId)))).get("items").get(0);
        assertThat(linea.get("bultos").asInt()).isEqualTo(1);
        assertThat(linea.get("cantidadTotal").asInt()).isEqualTo(6);
        assertThat(linea.get("precioUnitario").decimalValue()).isEqualByComparingTo("2824.73");
        // Y vuelve atrás desde Confirmar lista (aunque esté en pedidos ya no se bloquea).
        mockMvc.perform(autenticado(put("/api/listas/" + listaId + "/formato")).contentType("application/json")
                        .content("{\"items\":[{\"itemId\":%d,\"unidadesPorBulto\":8,\"precioPorBulto\":true}]}".formatted(choco)))
                .andExpect(status().isOk());
        assertThat(json(mockMvc.perform(autenticado(get("/api/pedidos/" + pedidoId)))).get("items").get(0).get("cantidadTotal").asInt()).isEqualTo(8);
        mockMvc.perform(autenticado(post("/api/pedidos/" + pedidoId + "/cancelar"))).andExpect(status().isOk());

        // La semana siguiente: lo ya confirmado se usa con el precio nuevo; solo se confirma lo nuevo.
        JsonNode r2 = importarPdf(proveedorId, listaPdf("00581  CHOCOLATADA BAGGIO 8 X 1 LT    17600,00",
                "01645  FILLS CLASICA 90 GRS CAJ X 18 UN    1200,00", "00999  JUGO NUEVO 6 X 1 LT    6000,00"));
        assertThat(r2.get("aConfirmar").asInt()).isEqualTo(1);
        enVenta = deProveedorEnSemana(proveedorId);
        assertThat(enVenta).hasSize(2);
        for (JsonNode i : enVenta) {
            if (i.get("codigoBarras").asText().equals("00581")) {
                assertThat(i.get("costoUnitario").decimalValue()).isEqualByComparingTo("2200");
            }
        }
    }

    private static byte[] listaPdf(String... productos) throws Exception {
        List<String> lineas = new ArrayList<>(List.of("Lista de Precios", "001  COMESTIBLES", "  001007  LECHES"));
        for (String p : productos) lineas.add("                  " + p);
        return com.distribuidora.compras.RemitoDePrueba.pdf(lineas.toArray(String[]::new));
    }

    private JsonNode importarPdf(long proveedorId, byte[] pdf) throws Exception {
        return json(mockMvc.perform(autenticado(multipart("/api/listas")
                        .file(new MockMultipartFile("archivo", "lista.pdf", "application/pdf", pdf))
                        .param("proveedorId", String.valueOf(proveedorId))))
                .andExpect(status().isOk()));
    }

    private List<JsonNode> deProveedorEnSemana(long proveedorId) throws Exception {
        List<JsonNode> res = new ArrayList<>();
        for (JsonNode i : semana()) {
            if (i.get("proveedorId").asLong() == proveedorId) res.add(i);
        }
        return res;
    }

    private void editar(long productoId, String nombre, Long categoriaId, String margen) throws Exception {
        mockMvc.perform(autenticado(put("/api/productos/" + productoId)).contentType("application/json")
                        .content("{\"nombre\":\"%s\",\"unidadesPorBulto\":10,\"categoriaId\":%s,\"margenPorcentaje\":%s,\"revisado\":true}"
                                .formatted(nombre, categoriaId, margen)))
                .andExpect(status().isOk());
    }

    private long crearProveedor(String nombre) throws Exception {
        return json(mockMvc.perform(autenticado(post("/api/proveedores")).contentType("application/json")
                        .content("{\"nombre\":\"" + nombre + "\"}"))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    private JsonNode confirmar(long proveedorId, byte[] excel) throws Exception {
        return json(mockMvc.perform(autenticado(multipart("/api/listas").file(archivo(excel))
                        .param("proveedorId", String.valueOf(proveedorId))))
                .andExpect(status().isOk()));
    }

    private JsonNode semana() throws Exception {
        return json(mockMvc.perform(autenticado(get("/api/semana"))).andExpect(status().isOk()));
    }

    private JsonNode buscarEnSemana(String codigo) throws Exception {
        for (JsonNode item : semana()) {
            if (item.get("codigoBarras").asText().equals(codigo)) {
                return item;
            }
        }
        return null;
    }

    private static List<String> codigos(JsonNode filas) {
        List<String> res = new ArrayList<>();
        filas.forEach(f -> res.add(f.get("codigoBarras").asText()));
        return res;
    }

    private static MockMultipartFile archivo(byte[] contenido) {
        return new MockMultipartFile("archivo", "lista.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", contenido);
    }

    private JsonNode json(org.springframework.test.web.servlet.ResultActions acciones) throws Exception {
        return mapper.readTree(acciones.andReturn().getResponse().getContentAsString());
    }

    private <T extends AbstractMockHttpServletRequestBuilder<T>> T autenticado(T builder) {
        builder.header("Authorization", "Bearer " + token);
        return builder;
    }
}
