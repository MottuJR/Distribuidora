package com.distribuidora.cobros;

import com.distribuidora.clientes.Cliente;
import com.distribuidora.clientes.ClienteService;
import com.distribuidora.cobros.dto.CobroRequest;
import com.distribuidora.cobros.dto.CobroResponse;
import com.distribuidora.cobros.dto.MedioRequest;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.ConflictoException;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import com.distribuidora.core.exception.ValidacionNegocioException;
import com.distribuidora.core.usuario.Rol;
import com.distribuidora.core.usuario.Usuario;
import com.distribuidora.core.usuario.UsuarioRepository;
import com.distribuidora.core.util.RangoFechas;
import com.distribuidora.pedidos.Pedido;
import com.distribuidora.pedidos.PedidoService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Service
public class CobroService {

    private static final Set<String> TIPOS_COMPROBANTE = Set.of("image/jpeg", "image/png", "image/webp", "image/heic",
            "application/pdf");

    private final CobroRepository cobroRepository;
    private final ComprobanteRepository comprobanteRepository;
    private final CuentaDestinoService cuentaDestinoService;
    private final ClienteService clienteService;
    private final PedidoService pedidoService;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;

    public CobroService(CobroRepository cobroRepository, ComprobanteRepository comprobanteRepository,
                        CuentaDestinoService cuentaDestinoService, ClienteService clienteService,
                        PedidoService pedidoService, UsuarioRepository usuarioRepository,
                        AuditoriaService auditoriaService) {
        this.cobroRepository = cobroRepository;
        this.comprobanteRepository = comprobanteRepository;
        this.cuentaDestinoService = cuentaDestinoService;
        this.clienteService = clienteService;
        this.pedidoService = pedidoService;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
    }

    /** El vendedor solo ve los cobros que hizo él. */
    @Transactional(readOnly = true)
    public List<CobroResponse> buscar(Long clienteId, LocalDate desde, LocalDate hasta, String emailUsuario) {
        Usuario usuario = usuario(emailUsuario);
        Instant inicio = desde != null ? RangoFechas.inicioDelDia(desde) : Instant.EPOCH;
        Instant fin = hasta != null ? RangoFechas.finDelDia(hasta) : Instant.now().plusSeconds(86_400);
        return cobroRepository.buscar(clienteId, inicio, fin).stream()
                .filter(c -> usuario.getRol() != Rol.VENDEDOR || c.getUsuario().getId().equals(usuario.getId()))
                .map(CobroResponse::from)
                .toList();
    }

    @Transactional
    public CobroResponse registrar(CobroRequest request, String emailUsuario) {
        Cliente cliente = clienteService.obtener(request.clienteId());
        Pedido pedido = request.pedidoId() == null ? null : pedidoService.paraCobrar(request.pedidoId(), cliente.getId());
        Cobro cobro = new Cobro(cliente, pedido, usuario(emailUsuario),
                request.observaciones() == null || request.observaciones().isBlank() ? null : request.observaciones().trim());
        int efectivos = 0;
        for (MedioRequest medio : request.medios()) {
            CuentaDestino cuenta = null;
            if (medio.tipo() == TipoMedio.TRANSFERENCIA) {
                if (medio.cuentaDestinoId() == null) {
                    throw new ValidacionNegocioException("Indicá a qué cuenta transfirió");
                }
                cuenta = cuentaDestinoService.obtener(medio.cuentaDestinoId());
            } else if (++efectivos > 1) {
                throw new ValidacionNegocioException("El efectivo va en una sola línea");
            }
            cobro.agregarMedio(medio.tipo(), medio.monto(), cuenta);
        }
        cobro = cobroRepository.save(cobro);
        auditoriaService.registrar(emailUsuario, "Cobro", cobro.getId(), AccionAuditoria.REGISTRAR_PAGO,
                "Cobro a " + cliente.getNombre() + " por $" + cobro.getTotal()
                        + (pedido != null ? " (pedido " + pedido.getId() + ")" : ""));
        return CobroResponse.from(cobro);
    }

    @Transactional
    public CobroResponse anular(Long id, String motivo, String emailUsuario) {
        Cobro cobro = obtener(id);
        if (cobro.isAnulado()) {
            throw new ConflictoException("El cobro ya estaba anulado");
        }
        cobro.anular(motivo.trim(), usuario(emailUsuario));
        auditoriaService.registrar(emailUsuario, "Cobro", id, AccionAuditoria.ACTUALIZAR,
                "Cobro anulado ($" + cobro.getTotal() + "): " + motivo.trim());
        return CobroResponse.from(cobro);
    }

    /** Anula una parte del cobro (el efectivo o una transferencia) y deja el resto vigente. */
    @Transactional
    public CobroResponse anularMedio(Long cobroId, Long medioId, String motivo, String emailUsuario) {
        Cobro cobro = obtener(cobroId);
        MedioCobro medio = cobro.getMedios().stream().filter(m -> m.getId().equals(medioId)).findFirst()
                .orElseThrow(() -> new RecursoNoEncontradoException("Medio de pago no encontrado: " + medioId));
        if (medio.isAnulado()) {
            throw new ConflictoException("Esa parte del cobro ya estaba anulada");
        }
        cobro.anularMedio(medio, motivo.trim(), usuario(emailUsuario));
        auditoriaService.registrar(emailUsuario, "Cobro", cobroId, AccionAuditoria.ACTUALIZAR,
                "Anulada una parte del cobro (" + (medio.getTipo() == TipoMedio.EFECTIVO ? "efectivo" : "transf. " + medio.getCuentaDestino().getNombre())
                        + " $" + medio.getMonto() + "): " + motivo.trim());
        return CobroResponse.from(cobro);
    }

    @Transactional
    public CobroResponse adjuntarComprobante(Long cobroId, Long medioId, MultipartFile archivo, String emailUsuario) {
        Cobro cobro = obtener(cobroId);
        MedioCobro medio = cobro.getMedios().stream().filter(m -> m.getId().equals(medioId)).findFirst()
                .orElseThrow(() -> new RecursoNoEncontradoException("Medio de pago no encontrado: " + medioId));
        if (medio.getTipo() != TipoMedio.TRANSFERENCIA) {
            throw new ValidacionNegocioException("Solo las transferencias llevan comprobante");
        }
        medio.setComprobanteId(guardarComprobante(archivo));
        auditoriaService.registrar(emailUsuario, "Cobro", cobroId, AccionAuditoria.ACTUALIZAR, "Comprobante adjuntado");
        return CobroResponse.from(cobro);
    }

    /** Guarda el archivo de un comprobante (imagen o PDF) y devuelve su id; también lo usan los socios. */
    @Transactional
    public Long guardarComprobante(MultipartFile archivo) {
        if (archivo.isEmpty() || archivo.getContentType() == null || !TIPOS_COMPROBANTE.contains(archivo.getContentType())) {
            throw new ValidacionNegocioException("El comprobante tiene que ser una imagen o un PDF");
        }
        try {
            return comprobanteRepository.save(new Comprobante(
                    archivo.getOriginalFilename() == null ? "comprobante" : archivo.getOriginalFilename(),
                    archivo.getContentType(), archivo.getBytes())).getId();
        } catch (IOException e) {
            throw new ValidacionNegocioException("No se pudo leer el archivo");
        }
    }

    @Transactional(readOnly = true)
    public Comprobante comprobante(Long id) {
        return comprobanteRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Comprobante no encontrado: " + id));
    }

    private Cobro obtener(Long id) {
        return cobroRepository.findCompleto(id).orElseThrow(() -> new RecursoNoEncontradoException("Cobro no encontrado: " + id));
    }

    private Usuario usuario(String email) {
        return usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + email));
    }
}
