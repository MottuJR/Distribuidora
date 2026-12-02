package com.distribuidora.listas;

import com.distribuidora.catalogo.FilaLista;
import com.distribuidora.catalogo.PrecioService;
import com.distribuidora.catalogo.PrecioVenta;
import com.distribuidora.catalogo.Producto;
import com.distribuidora.catalogo.ProductoService;
import com.distribuidora.configuracion.ConfiguracionService;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.ConflictoException;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import com.distribuidora.core.usuario.UsuarioRepository;
import com.distribuidora.listas.dto.FilaPrevia;
import com.distribuidora.listas.dto.HistorialCostoResponse;
import com.distribuidora.listas.dto.ItemListaResponse;
import com.distribuidora.listas.dto.ListaResponse;
import com.distribuidora.listas.dto.ProductoAusente;
import com.distribuidora.listas.dto.ResultadoImportacion;
import com.distribuidora.listas.dto.VistaPreviaLista;
import com.distribuidora.proveedores.Proveedor;
import com.distribuidora.proveedores.ProveedorService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ListaService {

    private final ListaProveedorRepository listaRepository;
    private final ItemListaRepository itemRepository;
    private final LectorListaExcel lector;
    private final ProveedorService proveedorService;
    private final ProductoService productoService;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;
    private final PrecioService precioService;
    private final ConfiguracionService configuracionService;
    private final ArchivoListaRepository archivoRepository;

    public ListaService(ListaProveedorRepository listaRepository, ItemListaRepository itemRepository,
                        ArchivoListaRepository archivoRepository,
                        LectorListaExcel lector, ProveedorService proveedorService, ProductoService productoService,
                        UsuarioRepository usuarioRepository, AuditoriaService auditoriaService,
                        PrecioService precioService, ConfiguracionService configuracionService) {
        this.archivoRepository = archivoRepository;
        this.precioService = precioService;
        this.configuracionService = configuracionService;
        this.listaRepository = listaRepository;
        this.itemRepository = itemRepository;
        this.lector = lector;
        this.proveedorService = proveedorService;
        this.productoService = productoService;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
    }

    /** Lee el archivo y lo compara contra el catálogo sin guardar nada. */
    @Transactional(readOnly = true)
    public VistaPreviaLista previsualizar(Long proveedorId, InputStream archivo) {
        Proveedor proveedor = proveedorService.obtener(proveedorId);
        LectorListaExcel.Resultado leido = lector.leer(archivo);
        Map<String, Producto> existentes = productoService.buscarPorCodigos(proveedorId, codigos(leido.filas()));

        List<FilaPrevia> nuevos = new ArrayList<>();
        List<FilaPrevia> cambiosPrecio = new ArrayList<>();
        List<FilaPrevia> cambiosNombre = new ArrayList<>();
        List<FilaPrevia> cambiosBulto = new ArrayList<>();
        int sinCambios = 0;

        for (FilaLista fila : leido.filas()) {
            Producto p = existentes.get(fila.codigoBarras());
            if (p == null) {
                nuevos.add(previa(fila, null));
                continue;
            }
            FilaPrevia previa = previa(fila, p);
            boolean cambio = false;
            if (p.getCostoUnitario().compareTo(fila.costoUnitario()) != 0) {
                cambiosPrecio.add(previa);
                cambio = true;
            }
            if (!p.getNombreProveedor().equalsIgnoreCase(fila.descripcion())) {
                cambiosNombre.add(previa);
                cambio = true;
            }
            if (p.getUnidadesPorBulto() != fila.unidadesPorBulto()) {
                cambiosBulto.add(previa);
                cambio = true;
            }
            if (!cambio) {
                sinCambios++;
            }
        }

        Optional<ListaProveedor> vigente = listaRepository.findByProveedorIdAndEstado(proveedorId, EstadoLista.VIGENTE);
        List<ProductoAusente> noVienen = vigente.map(l -> ausentes(l, codigos(leido.filas()))).orElse(List.of());

        return new VistaPreviaLista(proveedor.getId(), proveedor.getNombre(), leido.hojasLeidas(), leido.filas().size(), nuevos,
                cambiosPrecio, cambiosNombre, cambiosBulto, sinCambios, noVienen, leido.errores(),
                vigente.map(ListaProveedor::getId).orElse(null));
    }

    /**
     * Guarda la lista como VIGENTE (retirando la anterior del mismo proveedor) y da de alta o
     * actualiza cada producto del catálogo. Las filas con error se ignoran (ya se mostraron en la vista previa).
     */
    @Transactional
    public ResultadoImportacion confirmar(Long proveedorId, byte[] archivo, String nombreArchivo, String contentType,
                                          String emailUsuario) {
        Proveedor proveedor = proveedorService.obtener(proveedorId);
        LectorListaExcel.Resultado leido = lector.leer(new java.io.ByteArrayInputStream(archivo));
        Map<String, Producto> existentes = productoService.buscarPorCodigos(proveedorId, codigos(leido.filas()));

        Long retiradaId = listaRepository.findByProveedorIdAndEstado(proveedorId, EstadoLista.VIGENTE)
                .map(anterior -> {
                    anterior.retirar();
                    listaRepository.flush(); // libera el índice único de "una vigente por proveedor"
                    return anterior.getId();
                })
                .orElse(null);

        ListaProveedor lista = listaRepository.save(new ListaProveedor(proveedor, nombreArchivo,
                usuarioRepository.findByEmail(emailUsuario).orElse(null)));

        int nuevos = 0;
        List<ItemLista> items = new ArrayList<>();
        for (FilaLista fila : leido.filas()) {
            Producto existente = existentes.get(fila.codigoBarras());
            if (existente == null) {
                nuevos++;
            }
            Producto producto = productoService.registrarDesdeLista(proveedor, fila, existente);
            items.add(new ItemLista(lista, producto, fila));
        }
        itemRepository.saveAll(items);
        archivoRepository.save(new ArchivoLista(lista.getId(), nombreArchivo, contentType, archivo));

        auditoriaService.registrar(emailUsuario, "Lista", lista.getId(), AccionAuditoria.CREAR,
                "Lista de " + proveedor.getNombre() + ": " + items.size() + " productos (" + nuevos + " nuevos)"
                        + (retiradaId != null ? ", retira la lista " + retiradaId : ""));

        return new ResultadoImportacion(ListaResponse.from(lista, items.size()), nuevos, items.size() - nuevos,
                leido.errores().size(), retiradaId);
    }

    // --- Para el módulo de compras ---

    @Transactional(readOnly = true)
    public List<ListaProveedor> vigentes() {
        return listaRepository.findAllConProveedor().stream().filter(l -> l.getEstado() == EstadoLista.VIGENTE).toList();
    }

    @Transactional(readOnly = true)
    public ListaProveedor lista(Long id) {
        return obtener(id);
    }

    /** Ítems de una lista con su producto (y categoría) cargados. */
    @Transactional(readOnly = true)
    public List<ItemLista> itemsDe(Long listaId) {
        return itemRepository.findByListaId(listaId);
    }

    /** El Excel original de la lista (las importadas antes de guardarlo no lo tienen). */
    @Transactional(readOnly = true)
    public Optional<ArchivoLista> archivo(Long listaId) {
        return archivoRepository.findById(listaId);
    }

    @Transactional
    public ListaResponse retirar(Long listaId, String emailUsuario) {
        ListaProveedor lista = obtener(listaId);
        if (lista.getEstado() == EstadoLista.RETIRADA) {
            throw new ConflictoException("La lista ya estaba retirada");
        }
        lista.retirar();
        auditoriaService.registrar(emailUsuario, "Lista", listaId, AccionAuditoria.ACTUALIZAR,
                "Lista de " + lista.getProveedor().getNombre() + " retirada");
        return ListaResponse.from(lista, itemRepository.findByListaId(listaId).size());
    }

    @Transactional(readOnly = true)
    public List<ListaResponse> listar() {
        Map<Long, Long> cantidades = new HashMap<>();
        for (Object[] fila : itemRepository.contarPorLista()) {
            cantidades.put((Long) fila[0], (Long) fila[1]);
        }
        return listaRepository.findAllConProveedor().stream()
                .map(l -> ListaResponse.from(l, cantidades.getOrDefault(l.getId(), 0L)))
                .toList();
    }

    /** Productos de una lista (vigente o retirada). */
    @Transactional(readOnly = true)
    public List<ItemListaResponse> items(Long listaId) {
        ListaProveedor lista = obtener(listaId);
        Map<String, List<ItemLista>> vigentesPorCodigo = vigentesPorCodigo(itemRepository.findVigentes());
        BigDecimal margenGeneral = configuracionService.margenGeneral();
        return itemRepository.findByListaId(listaId).stream()
                .map(i -> response(i, lista.getProveedor(), vigentesPorCodigo, margenGeneral, true))
                .sorted(Comparator.comparing(ItemListaResponse::nombre))
                .toList();
    }

    /**
     * Lo que se le puede vender al cliente esta semana: todas las listas vigentes juntas, con precio
     * de venta. Con incluirCostos = false (vendedor) no se mandan costos ni márgenes.
     */
    @Transactional(readOnly = true)
    public List<ItemListaResponse> catalogoDeLaSemana(boolean incluirCostos) {
        List<ItemLista> vigentes = itemRepository.findVigentes();
        Map<String, List<ItemLista>> porCodigo = vigentesPorCodigo(vigentes);
        BigDecimal margenGeneral = configuracionService.margenGeneral();
        return vigentes.stream()
                .map(i -> response(i, i.getLista().getProveedor(), porCodigo, margenGeneral, incluirCostos))
                .sorted(Comparator.comparing(ItemListaResponse::nombre).thenComparing(ItemListaResponse::proveedorNombre))
                .toList();
    }

    /**
     * Para el módulo de pedidos: los ítems pedidos con su precio de venta actual. No valida que
     * la lista esté vigente (eso lo decide quien llama con {@link Oferta#vigente()}).
     */
    @Transactional(readOnly = true)
    public Map<Long, Oferta> ofertas(java.util.Collection<Long> itemListaIds) {
        BigDecimal margenGeneral = configuracionService.margenGeneral();
        Map<Long, Oferta> ofertas = new HashMap<>();
        for (ItemLista item : itemRepository.findConListaYProducto(itemListaIds)) {
            ofertas.put(item.getId(), new Oferta(item, precioService.calcular(item.getProducto(),
                    item.getCostoUnitario(), item.getUnidadesPorBulto(), margenGeneral)));
        }
        return ofertas;
    }

    /**
     * Para stock: de cada producto que viene en una lista vigente, su ítem y precio de esta semana
     * (un producto es de un solo proveedor y cada proveedor tiene una sola lista vigente).
     */
    @Transactional(readOnly = true)
    public Map<Long, Oferta> ofertasVigentesDeProductos(java.util.Collection<Long> productoIds) {
        if (productoIds.isEmpty()) return Map.of();
        BigDecimal margenGeneral = configuracionService.margenGeneral();
        Map<Long, Oferta> ofertas = new HashMap<>();
        for (ItemLista item : itemRepository.findVigentesDeProductos(productoIds)) {
            ofertas.put(item.getProducto().getId(), new Oferta(item, precioService.calcular(item.getProducto(),
                    item.getCostoUnitario(), item.getUnidadesPorBulto(), margenGeneral)));
        }
        return ofertas;
    }

    @Transactional(readOnly = true)
    public List<HistorialCostoResponse> historialDeProducto(Long productoId) {
        return itemRepository.findHistorialDeProducto(productoId).stream()
                .map(i -> new HistorialCostoResponse(i.getLista().getId(), i.getLista().getFechaCarga(),
                        i.getDescripcion(), i.getUnidadesPorBulto(), i.getCostoUnitario()))
                .toList();
    }

    private ListaProveedor obtener(Long id) {
        return listaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Lista no encontrada: " + id));
    }

    private List<ProductoAusente> ausentes(ListaProveedor vigente, Set<String> codigosNuevos) {
        return itemRepository.findByListaId(vigente.getId()).stream()
                .map(ItemLista::getProducto)
                .filter(p -> !codigosNuevos.contains(p.getCodigoBarras()))
                .map(p -> new ProductoAusente(p.getId(), p.getCodigoBarras(), p.getNombre()))
                .sorted(Comparator.comparing(ProductoAusente::nombre))
                .toList();
    }

    private static Map<String, List<ItemLista>> vigentesPorCodigo(List<ItemLista> vigentes) {
        return vigentes.stream().collect(Collectors.groupingBy(i -> i.getProducto().getCodigoBarras()));
    }

    private ItemListaResponse response(ItemLista i, Proveedor proveedor, Map<String, List<ItemLista>> vigentesPorCodigo,
                                       BigDecimal margenGeneral, boolean incluirCostos) {
        Producto p = i.getProducto();
        List<ItemLista> mismos = vigentesPorCodigo.getOrDefault(p.getCodigoBarras(), List.of());
        BigDecimal mejor = mismos.stream().map(ItemLista::getCostoUnitario).min(BigDecimal::compareTo)
                .orElse(i.getCostoUnitario());
        PrecioVenta precio = precioService.calcular(p, i.getCostoUnitario(), i.getUnidadesPorBulto(), margenGeneral);
        BigDecimal costoBulto = i.getCostoUnitario().multiply(BigDecimal.valueOf(i.getUnidadesPorBulto()))
                .setScale(2, java.math.RoundingMode.HALF_UP);
        return new ItemListaResponse(i.getId(), i.getLista().getId(), p.getId(), proveedor.getId(), proveedor.getNombre(),
                p.getCodigoBarras(), p.getNombre(), i.getPresentacion(), i.getUnidadesPorBulto(),
                precio.precioUnitario(), precio.precioBulto(),
                incluirCostos ? i.getCostoUnitario() : null,
                incluirCostos ? costoBulto : null,
                incluirCostos ? precio.margenPorcentaje() : null,
                incluirCostos ? precio.origenMargen() : null,
                i.getRubro(),
                p.getCategoria() != null ? p.getCategoria().getId() : null,
                p.getCategoria() != null ? p.getCategoria().getNombre() : null,
                p.getEstadoRevision(), incluirCostos ? mejor : null, mismos.size(), i.getLista().isPedidosCerrados());
    }

    private static FilaPrevia previa(FilaLista fila, Producto p) {
        return new FilaPrevia(fila.rubro(), fila.numeroFila(), p != null ? p.getId() : null, fila.codigoBarras(), fila.descripcion(),
                p != null ? p.getNombre() : null, p != null ? p.getNombreProveedor() : null, fila.presentacion(),
                fila.unidadesPorBulto(), p != null ? p.getUnidadesPorBulto() : null, fila.costoUnitario(),
                p != null ? p.getCostoUnitario() : null);
    }

    private static Set<String> codigos(List<FilaLista> filas) {
        return filas.stream().map(FilaLista::codigoBarras).collect(Collectors.toSet());
    }
}
