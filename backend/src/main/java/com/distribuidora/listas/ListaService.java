package com.distribuidora.listas;

import com.distribuidora.catalogo.MargenesCliente;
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
import com.distribuidora.core.usuario.Usuario;
import com.distribuidora.core.usuario.UsuarioRepository;
import com.distribuidora.listas.dto.FilaPrevia;
import com.distribuidora.listas.dto.FormatoRequest;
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
    private final LectorListaPdf lectorPdf;

    public ListaService(ListaProveedorRepository listaRepository, ItemListaRepository itemRepository,
                        ArchivoListaRepository archivoRepository, LectorListaPdf lectorPdf,
                        LectorListaExcel lector, ProveedorService proveedorService, ProductoService productoService,
                        UsuarioRepository usuarioRepository, AuditoriaService auditoriaService,
                        PrecioService precioService, ConfiguracionService configuracionService) {
        this.archivoRepository = archivoRepository;
        this.lectorPdf = lectorPdf;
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
    public VistaPreviaLista previsualizar(Long proveedorId, byte[] archivo) {
        Proveedor proveedor = proveedorService.obtener(proveedorId);
        Lectura leido = leer(proveedorId, archivo);
        Map<String, Producto> existentes = leido.existentes();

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
                vigente.map(ListaProveedor::getId).orElse(null), leido.aConfirmar());
    }

    /**
     * Guarda la lista como VIGENTE (retirando la anterior del mismo proveedor) y da de alta o
     * actualiza cada producto del catálogo. Las filas con error se ignoran (ya se mostraron en la vista previa).
     */
    @Transactional
    public ResultadoImportacion confirmar(Long proveedorId, byte[] archivo, String nombreArchivo, String contentType,
                                          String emailUsuario) {
        Proveedor proveedor = proveedorService.obtener(proveedorId);
        Lectura leido = leer(proveedorId, archivo);
        Map<String, Producto> existentes = leido.existentes();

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
            ItemLista item = new ItemLista(lista, producto, fila);
            LectorListaPdf.Precio formato = leido.formatos().get(fila.codigoBarras());
            if (formato != null) {
                boolean aConfirmar = existente == null || existente.getPrecioPorBulto() == null;
                item.formato(formato.precioLista(), formato.precioPorBulto(), aConfirmar);
                if (!aConfirmar) producto.setPrecioPorBulto(formato.precioPorBulto());
            }
            items.add(item);
        }
        itemRepository.saveAll(items);
        archivoRepository.save(new ArchivoLista(lista.getId(), nombreArchivo, contentType, archivo));

        auditoriaService.registrar(emailUsuario, "Lista", lista.getId(), AccionAuditoria.CREAR,
                "Lista de " + proveedor.getNombre() + ": " + items.size() + " productos (" + nuevos + " nuevos)"
                        + (retiradaId != null ? ", retira la lista " + retiradaId : "")
                        + (leido.aConfirmar() > 0 ? ". " + leido.aConfirmar() + " a confirmar (unidades por bulto y precio)" : ""));

        return new ResultadoImportacion(ListaResponse.from(lista, items.size(), leido.aConfirmar()), nuevos, items.size() - nuevos,
                leido.errores().size(), retiradaId, leido.aConfirmar());
    }

    /**
     * Lo leído del archivo, ya con el costo por unidad. formatos: solo en listas en PDF, por código,
     * el precio original y si es por caja (lo confirmado antes o, si es nuevo, lo adivinado).
     */
    private record Lectura(List<FilaLista> filas, List<LectorListaExcel.ErrorFila> errores, List<String> hojasLeidas,
                           Map<String, Producto> existentes, Map<String, LectorListaPdf.Precio> formatos, int aConfirmar) {
    }

    /** Excel (Mariano Max) o PDF (Baggio), según el contenido del archivo. */
    private Lectura leer(Long proveedorId, byte[] archivo) {
        if (!LectorListaPdf.esPdf(archivo)) {
            LectorListaExcel.Resultado r = lector.leer(new java.io.ByteArrayInputStream(archivo));
            return new Lectura(r.filas(), r.errores(), r.hojasLeidas(),
                    productoService.buscarPorCodigos(proveedorId, codigos(r.filas())), Map.of(), 0);
        }
        LectorListaPdf.Resultado r = lectorPdf.leer(archivo);
        Map<String, Producto> existentes = productoService.buscarPorCodigos(proveedorId, codigos(r.filas()));
        List<FilaLista> filas = new ArrayList<>();
        Map<String, LectorListaPdf.Precio> formatos = new HashMap<>();
        int aConfirmar = 0;
        for (FilaLista f : r.filas()) {
            LectorListaPdf.Precio leido = r.precios().get(f.codigoBarras());
            Producto p = existentes.get(f.codigoBarras());
            // Ya confirmado otra semana: se usa lo que quedó (el proveedor no cambia si un precio es por caja o por unidad).
            LectorListaPdf.Precio formato = p != null && p.getPrecioPorBulto() != null
                    ? new LectorListaPdf.Precio(leido.precioLista(), p.getUnidadesPorBulto(), p.getPrecioPorBulto())
                    : leido;
            if (p == null || p.getPrecioPorBulto() == null) aConfirmar++;
            formatos.put(f.codigoBarras(), formato);
            filas.add(new FilaLista(f.rubro(), f.numeroFila(), f.codigoBarras(), f.descripcion(), f.presentacion(),
                    formato.unidadesPorBulto(), ItemLista.costoPorUnidad(formato.precioLista(), formato.unidadesPorBulto(),
                    formato.precioPorBulto())));
        }
        return new Lectura(filas, r.errores(), r.rubros(), existentes, formatos, aConfirmar);
    }

    /**
     * Listas en PDF: el dueño confirma (o corrige) cuántas unidades trae la caja y si el precio es por
     * caja. Queda guardado en el producto para las semanas siguientes. No se puede cambiar si ya hay
     * pedidos con ese producto de esta lista.
     */
    @Transactional
    public List<ItemListaResponse> confirmarFormato(Long listaId, FormatoRequest request, String emailUsuario) {
        ListaProveedor lista = obtener(listaId);
        Map<Long, ItemLista> items = itemRepository.findByListaId(listaId).stream()
                .collect(Collectors.toMap(ItemLista::getId, java.util.function.Function.identity()));
        int cambiados = 0;
        for (FormatoRequest.Item r : request.items()) {
            ItemLista item = items.get(r.itemId());
            if (item == null) {
                throw new RecursoNoEncontradoException("El producto " + r.itemId() + " no es de esta lista");
            }
            if (item.getPrecioLista() == null) {
                throw new com.distribuidora.core.exception.ValidacionNegocioException(
                        "Solo se confirma en listas cargadas en PDF: " + item.getDescripcion());
            }
            // Si ya está en pedidos, CorreccionFormatoService después corrige esos pedidos.
            item.confirmarFormato(r.unidadesPorBulto(), r.precioPorBulto());
            Producto p = item.getProducto();
            p.setPrecioPorBulto(r.precioPorBulto());
            if (lista.getEstado() == EstadoLista.VIGENTE) {
                p.setUnidadesPorBulto(r.unidadesPorBulto());
                p.setCostoUnitario(item.getCostoUnitario());
            }
            cambiados++;
        }
        auditoriaService.registrar(emailUsuario, "Lista", listaId, AccionAuditoria.ACTUALIZAR,
                "Lista de " + lista.getProveedor().getNombre() + ": " + cambiados + " productos confirmados (bulto y precio)");
        return items(listaId);
    }

    /** El dueño corrigió el costo del producto: los renglones de las listas vigentes pasan a ese costo. */
    @Transactional
    public void cambiarCostoVigente(Long productoId, BigDecimal costoUnitario) {
        itemRepository.findVigentesDeProductos(List.of(productoId)).forEach(i -> i.cambiarCosto(costoUnitario));
    }

    /** El renglón de la lista vigente en PDF de un producto (el que tiene precio por unidad o por caja). */
    @Transactional(readOnly = true)
    public Optional<ItemLista> itemPdfVigente(Long productoId) {
        return itemRepository.findVigentesDeProductos(List.of(productoId)).stream()
                .filter(i -> i.getPrecioLista() != null).findFirst();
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

    /** El Excel original de la lista (las importadas antes de guardarlo no lo tienen; las listas en PDF tampoco). */
    @Transactional(readOnly = true)
    public Optional<ArchivoLista> archivo(Long listaId) {
        return archivoRepository.findById(listaId).filter(a -> !LectorListaPdf.esPdf(a.getDatos()));
    }

    // --- Compra para el depósito ---

    @Transactional
    public ListaProveedor nuevaParaDeposito(Proveedor proveedor, Usuario usuario) {
        return listaRepository.save(ListaProveedor.paraDeposito(proveedor, usuario));
    }

    /** Agrega el producto a la lista de una compra para el depósito (o le cambia el costo si ya estaba). */
    @Transactional
    public ItemLista itemDeposito(ListaProveedor lista, Producto producto, BigDecimal costoUnitario) {
        ItemLista item = itemRepository.findByListaId(lista.getId()).stream()
                .filter(i -> i.getProducto().getId().equals(producto.getId())).findFirst().orElse(null);
        if (item == null) {
            item = itemRepository.save(new ItemLista(lista, producto, new FilaLista(producto.getRubro(), 0, producto.getCodigoBarras(),
                    producto.getNombre(), producto.getPresentacion(), producto.getUnidadesPorBulto(), costoUnitario)));
        } else {
            item.cambiarCosto(costoUnitario);
        }
        return item;
    }

    @Transactional
    public void borrarItem(ItemLista item) {
        itemRepository.delete(item);
    }

    @Transactional
    public void borrarListaDeposito(ListaProveedor lista) {
        if (lista.getEstado() != EstadoLista.DEPOSITO) {
            throw new ConflictoException("Solo se borran las listas de compras para el depósito");
        }
        itemRepository.deleteAll(itemRepository.findByListaId(lista.getId()));
        listaRepository.delete(lista);
    }

    @Transactional
    public ListaResponse retirar(Long listaId, String emailUsuario) {
        ListaProveedor lista = obtener(listaId);
        if (lista.getEstado() == EstadoLista.DEPOSITO) {
            throw new ConflictoException("Es la lista de una compra para el depósito");
        }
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
        Map<Long, long[]> cantidades = new HashMap<>();
        for (Object[] fila : itemRepository.contarPorLista()) {
            cantidades.put((Long) fila[0], new long[]{((Number) fila[1]).longValue(), ((Number) fila[2]).longValue()});
        }
        return listaRepository.findAllConProveedor().stream()
                .filter(l -> l.getEstado() != EstadoLista.DEPOSITO)
                .map(l -> {
                    long[] c = cantidades.getOrDefault(l.getId(), new long[2]);
                    return ListaResponse.from(l, c[0], c[1]);
                })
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
        return catalogoDeLaSemana(incluirCostos, MargenesCliente.NINGUNO);
    }

    /** margenesCliente: los márgenes especiales del cliente al que se le toma el pedido. */
    @Transactional(readOnly = true)
    public List<ItemListaResponse> catalogoDeLaSemana(boolean incluirCostos, MargenesCliente margenesCliente) {
        List<ItemLista> vigentes = itemRepository.findVigentes().stream().filter(i -> !i.isAConfirmar()).toList();
        Map<String, List<ItemLista>> porCodigo = vigentesPorCodigo(vigentes);
        BigDecimal margenGeneral = configuracionService.margenGeneral();
        return vigentes.stream()
                .map(i -> response(i, i.getLista().getProveedor(), porCodigo, margenGeneral, incluirCostos, margenesCliente))
                .sorted(Comparator.comparing(ItemListaResponse::nombre).thenComparing(ItemListaResponse::proveedorNombre))
                .toList();
    }

    /**
     * Para el módulo de pedidos: los ítems pedidos con su precio de venta actual. No valida que
     * la lista esté vigente (eso lo decide quien llama con {@link Oferta#vigente()}).
     */
    @Transactional(readOnly = true)
    public Map<Long, Oferta> ofertas(java.util.Collection<Long> itemListaIds) {
        return ofertas(itemListaIds, MargenesCliente.NINGUNO);
    }

    /** Igual, con los márgenes especiales del cliente del pedido (proveedorId → margen). */
    @Transactional(readOnly = true)
    public Map<Long, Oferta> ofertas(java.util.Collection<Long> itemListaIds, MargenesCliente margenesCliente) {
        BigDecimal margenGeneral = configuracionService.margenGeneral();
        Map<Long, Oferta> ofertas = new HashMap<>();
        for (ItemLista item : itemRepository.findConListaYProducto(itemListaIds)) {
            ofertas.put(item.getId(), new Oferta(item, precioService.calcular(item.getProducto(),
                    item.getCostoUnitario(), item.getUnidadesPorBulto(), margenGeneral, margenesCliente)));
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
            if (item.isAConfirmar()) continue;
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
        return response(i, proveedor, vigentesPorCodigo, margenGeneral, incluirCostos, MargenesCliente.NINGUNO);
    }

    private ItemListaResponse response(ItemLista i, Proveedor proveedor, Map<String, List<ItemLista>> vigentesPorCodigo,
                                       BigDecimal margenGeneral, boolean incluirCostos, MargenesCliente margenesCliente) {
        Producto p = i.getProducto();
        List<ItemLista> mismos = vigentesPorCodigo.getOrDefault(p.getCodigoBarras(), List.of());
        BigDecimal mejor = mismos.stream().map(ItemLista::getCostoUnitario).min(BigDecimal::compareTo)
                .orElse(i.getCostoUnitario());
        PrecioVenta precio = precioService.calcular(p, i.getCostoUnitario(), i.getUnidadesPorBulto(), margenGeneral, margenesCliente);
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
                p.getEstadoRevision(), incluirCostos ? mejor : null, mismos.size(), i.getLista().isPedidosCerrados(),
                incluirCostos ? i.getPrecioLista() : null, i.getPrecioPorBulto(), i.isAConfirmar());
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
