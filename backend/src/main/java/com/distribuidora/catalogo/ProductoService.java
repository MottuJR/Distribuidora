package com.distribuidora.catalogo;

import com.distribuidora.catalogo.dto.ActualizarProductoRequest;
import com.distribuidora.catalogo.dto.CrearProductoRequest;
import com.distribuidora.catalogo.dto.ProductoResponse;
import com.distribuidora.catalogo.dto.RevisarLoteRequest;
import com.distribuidora.configuracion.ConfiguracionService;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.ConflictoException;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import com.distribuidora.proveedores.Proveedor;
import com.distribuidora.proveedores.ProveedorService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProductoService {

    private final ProductoRepository productoRepository;
    private final CategoriaService categoriaService;
    private final AuditoriaService auditoriaService;
    private final PrecioService precioService;
    private final ConfiguracionService configuracionService;
    private final ProveedorService proveedorService;

    public ProductoService(ProductoRepository productoRepository, CategoriaService categoriaService,
                           AuditoriaService auditoriaService, PrecioService precioService,
                           ConfiguracionService configuracionService, ProveedorService proveedorService) {
        this.proveedorService = proveedorService;
        this.precioService = precioService;
        this.configuracionService = configuracionService;
        this.productoRepository = productoRepository;
        this.categoriaService = categoriaService;
        this.auditoriaService = auditoriaService;
    }

    @Transactional(readOnly = true)
    public List<ProductoResponse> buscar(Long proveedorId, Long categoriaId, boolean sinCategoria,
                                         EstadoRevision estado, String rubro, String texto) {
        java.math.BigDecimal margenGeneral = configuracionService.margenGeneral();
        String filtro = texto == null ? "" : texto.trim().toLowerCase(Locale.ROOT);
        return productoRepository.buscar(proveedorId, categoriaId, sinCategoria, estado).stream()
                .filter(p -> rubro == null || rubro.isBlank() || rubro.equalsIgnoreCase(p.getRubro()))
                .filter(p -> filtro.isEmpty()
                        || p.getNombre().toLowerCase(Locale.ROOT).contains(filtro)
                        || p.getNombreProveedor().toLowerCase(Locale.ROOT).contains(filtro)
                        || p.getCodigoBarras().contains(filtro))
                .map(p -> response(p, margenGeneral))
                .toList();
    }

    private ProductoResponse response(Producto p, java.math.BigDecimal margenGeneral) {
        return ProductoResponse.from(p, precioService.calcular(p, p.getCostoUnitario(), p.getUnidadesPorBulto(), margenGeneral));
    }

    @Transactional
    public void cambiarCosto(Long id, java.math.BigDecimal costo, String emailUsuario) {
        Producto producto = obtener(id);
        java.math.BigDecimal antes = producto.getCostoUnitario();
        producto.setCostoUnitario(costo);
        auditoriaService.registrar(emailUsuario, "Producto", id, AccionAuditoria.ACTUALIZAR,
                "Costo de " + producto.getNombre() + ": $" + (antes == null ? "-" : antes.setScale(2, java.math.RoundingMode.HALF_UP))
                        + " → $" + costo.setScale(2, java.math.RoundingMode.HALF_UP) + " (lista de la semana y depósito)");
    }

    @Transactional(readOnly = true)
    public ProductoResponse detalle(Long id) {
        return response(obtener(id), configuracionService.margenGeneral());
    }

    @Transactional(readOnly = true)
    public long contarARevisar() {
        return productoRepository.countByEstadoRevision(EstadoRevision.A_REVISAR);
    }

    @Transactional(readOnly = true)
    public Producto obtener(Long id) {
        return productoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Producto no encontrado: " + id));
    }

    /** Productos ya conocidos de un proveedor, indexados por código de barras. */
    @Transactional(readOnly = true)
    public Map<String, Producto> buscarPorCodigos(Long proveedorId, Collection<String> codigos) {
        if (codigos.isEmpty()) {
            return Map.of();
        }
        return productoRepository.findByProveedorIdAndCodigoBarrasIn(proveedorId, codigos).stream()
                .collect(Collectors.toMap(Producto::getCodigoBarras, Function.identity()));
    }

    /**
     * Alta o actualización desde una lista confirmada. Un producto nuevo entra con el nombre del
     * proveedor y queda A_REVISAR; uno existente conserva nuestro nombre, categoría y margen, y
     * solo toma del proveedor costo, presentación, unidades por bulto y el nombre "del proveedor".
     */
    @Transactional
    public Producto registrarDesdeLista(Proveedor proveedor, FilaLista fila, Producto existente) {
        if (existente == null) {
            Producto nuevo = new Producto(proveedor, fila.codigoBarras(), fila.descripcion(),
                    fila.presentacion(), fila.unidadesPorBulto(), fila.costoUnitario());
            nuevo.setRubro(fila.rubro());
            return productoRepository.save(nuevo);
        }
        existente.setNombreProveedor(fila.descripcion());
        existente.setPresentacion(fila.presentacion());
        existente.setUnidadesPorBulto(fila.unidadesPorBulto());
        existente.setCostoUnitario(fila.costoUnitario());
        existente.setRubro(fila.rubro());
        existente.setActivo(true);
        return existente;
    }

    /**
     * Alta a mano (productos que no vienen en la lista de la semana, o para el control del depósito). Queda
     * revisado (lo cargó el dueño). Sin código de barras se le pone uno interno: MAN-000123 (con el id).
     */
    /** Productos del proveedor con alguno de estos códigos (con o sin ceros adelante), por código sin ceros. */
    @Transactional(readOnly = true)
    public Map<String, Producto> porCodigos(Long proveedorId, java.util.Collection<String> codigos) {
        java.util.Set<String> variantes = new java.util.HashSet<>();
        for (String c : codigos) {
            String sin = c.strip().replaceFirst("^0+", "");
            if (sin.isEmpty()) continue;
            variantes.add(sin);
            for (int largo = sin.length() + 1; largo <= 14; largo++) variantes.add("0".repeat(largo - sin.length()) + sin);
        }
        Map<String, Producto> res = new java.util.HashMap<>();
        if (variantes.isEmpty()) return res;
        for (Producto p : productoRepository.findByProveedorIdAndCodigoBarrasIn(proveedorId, variantes)) {
            res.putIfAbsent(p.getCodigoBarras().replaceFirst("^0+", ""), p);
        }
        return res;
    }

    @Transactional
    public ProductoResponse crear(CrearProductoRequest request, String emailUsuario) {
        Proveedor proveedor = proveedorService.obtener(request.proveedorId());
        String codigo = request.codigoBarras() == null ? "" : request.codigoBarras().replaceAll("\s", "");
        if (!codigo.isEmpty() && !productoRepository.findByProveedorIdAndCodigoBarrasIn(proveedor.getId(), List.of(codigo)).isEmpty()) {
            throw new ConflictoException(proveedor.getNombre() + " ya tiene un producto con el código " + codigo);
        }
        String nombre = request.nombre().trim();
        Producto producto = new Producto(proveedor, codigo.isEmpty() ? "MAN-" + java.util.UUID.randomUUID().toString().substring(0, 20) : codigo,
                nombre, request.presentacion() == null || request.presentacion().isBlank() ? null : request.presentacion().trim(),
                request.unidadesPorBulto(), request.costoUnitario().setScale(4, java.math.RoundingMode.HALF_UP));
        producto.setCategoria(request.categoriaId() == null ? null : categoriaService.obtener(request.categoriaId()));
        producto.setMargenPorcentaje(request.margenPorcentaje());
        producto.setEstadoRevision(EstadoRevision.REVISADO);
        producto = productoRepository.saveAndFlush(producto);
        if (codigo.isEmpty()) {
            producto.setCodigoBarras(String.format("MAN-%06d", producto.getId()));
        }
        auditoriaService.registrar(emailUsuario, "Producto", producto.getId(), AccionAuditoria.CREAR,
                "Alta a mano: " + nombre + " de " + proveedor.getNombre() + " (código " + producto.getCodigoBarras() + ")");
        return response(producto, configuracionService.margenGeneral());
    }

    @Transactional
    public ProductoResponse actualizar(Long id, ActualizarProductoRequest request, String emailUsuario) {
        Producto producto = obtener(id);
        StringBuilder detalle = new StringBuilder("Edición de ").append(request.nombre().trim());
        if (!Objects.equals(producto.getMargenPorcentaje(), request.margenPorcentaje())) {
            detalle.append(" (margen ").append(producto.getMargenPorcentaje()).append(" → ")
                    .append(request.margenPorcentaje()).append(")");
        }
        producto.setNombre(request.nombre().trim());
        producto.setPresentacion(request.presentacion() == null || request.presentacion().isBlank()
                ? null : request.presentacion().trim());
        producto.setUnidadesPorBulto(request.unidadesPorBulto());
        producto.setCategoria(request.categoriaId() == null ? null : categoriaService.obtener(request.categoriaId()));
        producto.setMargenPorcentaje(request.margenPorcentaje());
        producto.setEstadoRevision(request.revisado() ? EstadoRevision.REVISADO : EstadoRevision.A_REVISAR);
        if (request.precioPorBulto() != null && producto.getPrecioPorBulto() != null
                && !request.precioPorBulto().equals(producto.getPrecioPorBulto())) {
            producto.setPrecioPorBulto(request.precioPorBulto());
            detalle.append(" (precio de la lista ").append(request.precioPorBulto() ? "por caja" : "por unidad").append(")");
        }
        auditoriaService.registrar(emailUsuario, "Producto", id, AccionAuditoria.ACTUALIZAR, detalle.toString());
        return response(producto, configuracionService.margenGeneral());
    }

    /** Usa el nombre que mandó el proveedor en la última lista como nuestro nombre. */
    @Transactional
    public ProductoResponse aceptarNombreProveedor(Long id, String emailUsuario) {
        Producto producto = obtener(id);
        String anterior = producto.getNombre();
        producto.setNombre(producto.getNombreProveedor());
        auditoriaService.registrar(emailUsuario, "Producto", id, AccionAuditoria.ACTUALIZAR,
                "Nombre \"" + anterior + "\" → \"" + producto.getNombre() + "\" (nombre del proveedor)");
        return response(producto, configuracionService.margenGeneral());
    }

    @Transactional
    public int revisarLote(RevisarLoteRequest request, String emailUsuario) {
        Categoria categoria = request.categoriaId() == null ? null : categoriaService.obtener(request.categoriaId());
        List<Producto> productos = productoRepository.findAllById(request.productoIds());
        for (Producto producto : productos) {
            producto.setEstadoRevision(EstadoRevision.REVISADO);
            if (categoria != null) {
                producto.setCategoria(categoria);
            }
        }
        auditoriaService.registrar(emailUsuario, "Producto", null, AccionAuditoria.ACTUALIZAR,
                productos.size() + " productos marcados como revisados"
                        + (categoria != null ? " con categoría " + categoria.getNombre() : ""));
        return productos.size();
    }
}
