package com.distribuidora.socios;

import com.distribuidora.cobros.CobroService;
import com.distribuidora.core.auditoria.AccionAuditoria;
import com.distribuidora.core.auditoria.AuditoriaService;
import com.distribuidora.core.exception.ConflictoException;
import com.distribuidora.core.exception.RecursoNoEncontradoException;
import com.distribuidora.core.exception.ValidacionNegocioException;
import com.distribuidora.core.usuario.Usuario;
import com.distribuidora.core.usuario.UsuarioRepository;
import com.distribuidora.socios.dto.CuentaSocioResponse;
import com.distribuidora.socios.dto.MovimientoSocioRequest;
import com.distribuidora.socios.dto.MovimientoSocioResponse;
import com.distribuidora.socios.dto.SocioRequest;
import com.distribuidora.socios.dto.SocioResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Socios de la distribuidora y su saldo (solo el dueño). Saldo positivo = nos debe; negativo = le debemos.
 * Suma sola lo que los clientes transfirieron a sus cuentas (nos debe) y resta los gastos pagados desde
 * ellas; préstamos, devoluciones y entregas se cargan a mano. Los dueños no llevan saldo.
 */
@Service
public class SocioService {

    private final SocioRepository socioRepository;
    private final MovimientoSocioRepository movimientoRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;
    private final CobroService cobroService;

    public SocioService(SocioRepository socioRepository, MovimientoSocioRepository movimientoRepository,
                        UsuarioRepository usuarioRepository, AuditoriaService auditoriaService, CobroService cobroService) {
        this.cobroService = cobroService;
        this.socioRepository = socioRepository;
        this.movimientoRepository = movimientoRepository;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
    }

    private record Totales(BigDecimal cobrado, BigDecimal saldo) {
    }

    @Transactional(readOnly = true)
    public List<SocioResponse> listar() {
        Map<Long, Totales> totales = new HashMap<>();
        for (Object[] f : movimientoRepository.totalesPorSocio()) {
            BigDecimal cobrado = (BigDecimal) f[1];
            totales.put(((Number) f[0]).longValue(),
                    new Totales(cobrado, cobrado.subtract((BigDecimal) f[2]).add((BigDecimal) f[3])));
        }
        Map<Long, List<String>> cuentas = cuentas();
        return socioRepository.findAllByOrderByNombreAsc().stream()
                .map(s -> respuesta(s, cuentas, totales.getOrDefault(s.getId(), new Totales(BigDecimal.ZERO, BigDecimal.ZERO))))
                .toList();
    }

    @Transactional
    public SocioResponse crear(SocioRequest request, String emailUsuario) {
        String nombre = request.nombre().trim();
        if (socioRepository.existsByNombreIgnoreCase(nombre)) {
            throw new ConflictoException("Ya existe un socio con ese nombre");
        }
        Socio socio = new Socio(nombre);
        aplicar(socio, request);
        socio = socioRepository.save(socio);
        auditoriaService.registrar(emailUsuario, "Socio", socio.getId(), AccionAuditoria.CREAR,
                "Alta de " + nombre + (socio.isEsDueno() ? " (dueño)" : ""));
        return cuenta(socio.getId()).socio();
    }

    @Transactional
    public SocioResponse actualizar(Long id, SocioRequest request, String emailUsuario) {
        Socio socio = obtener(id);
        String nombre = request.nombre().trim();
        if (socioRepository.existsByNombreIgnoreCaseAndIdNot(nombre, id)) {
            throw new ConflictoException("Ya existe un socio con ese nombre");
        }
        socio.setNombre(nombre);
        aplicar(socio, request);
        if (request.activo() != null) {
            socio.setActivo(request.activo());
        }
        auditoriaService.registrar(emailUsuario, "Socio", id, AccionAuditoria.ACTUALIZAR, "Edición de " + nombre);
        return cuenta(id).socio();
    }

    /** Todos los movimientos del socio con el saldo acumulado, del más reciente al más viejo. */
    @Transactional(readOnly = true)
    public CuentaSocioResponse cuenta(Long socioId) {
        Socio socio = obtener(socioId);
        record Fila(LocalDateTime orden, LocalDate fecha, String origen, Long movimientoId, Long referenciaId,
                    String descripcion, String medio, BigDecimal nosDebe, String usuario, boolean anulado, String motivo,
                    Long comprobanteId) {
        }
        List<Fila> filas = new ArrayList<>();
        for (Object[] f : movimientoRepository.cobrosEnCuentas(socioId)) {
            LocalDateTime cuando = fechaHora(f[2]);
            filas.add(new Fila(cuando, cuando.toLocalDate(), "COBRO", null, ((Number) f[1]).longValue(),
                    "Cobro N° " + f[1] + " de " + f[5] + " a " + f[4], "TRANSFERENCIA", (BigDecimal) f[3],
                    (String) f[6], Boolean.TRUE.equals(f[8]), (String) f[9], f[7] == null ? null : ((Number) f[7]).longValue()));
        }
        for (Object[] f : movimientoRepository.gastosDesdeCuentas(socioId)) {
            LocalDate fecha = fecha(f[1]);
            filas.add(new Fila(fecha.atStartOfDay(), fecha, "GASTO", null, ((Number) f[0]).longValue(),
                    "Gasto N° " + f[0] + " (" + f[4] + ": " + f[5] + ") desde " + f[3], "TRANSFERENCIA",
                    ((BigDecimal) f[2]).negate(), (String) f[6], Boolean.TRUE.equals(f[7]), (String) f[8],
                    f[9] == null ? null : ((Number) f[9]).longValue()));
        }
        for (MovimientoSocio m : movimientoRepository.deSocio(socioId)) {
            LocalDateTime creado = m.getCreatedAt() != null ? LocalDateTime.ofInstant(m.getCreatedAt(), ZoneId.systemDefault())
                    : m.getFecha().atStartOfDay();
            filas.add(new Fila(m.getFecha().atTime(creado.toLocalTime()), m.getFecha(), m.getTipo().name(), m.getId(), null,
                    m.getTipo().getEtiqueta() + (m.getDetalle() != null ? ": " + m.getDetalle() : ""), m.getMedio().name(),
                    m.getMonto().multiply(BigDecimal.valueOf(m.getTipo().getSigno())), m.getUsuario().getNombre(),
                    m.isAnulado(), m.getMotivoAnulacion(), m.getComprobanteId()));
        }
        filas.sort(Comparator.comparing(Fila::orden));

        List<MovimientoSocioResponse> movimientos = new ArrayList<>();
        BigDecimal saldo = BigDecimal.ZERO;
        BigDecimal cobrado = BigDecimal.ZERO;
        for (Fila f : filas) {
            if (!f.anulado()) {
                saldo = saldo.add(f.nosDebe());
                if (f.origen().equals("COBRO")) cobrado = cobrado.add(f.nosDebe());
            }
            boolean suma = f.nosDebe().signum() > 0;
            movimientos.add(new MovimientoSocioResponse(f.fecha(), f.origen(), f.movimientoId(), f.referenciaId(),
                    f.descripcion(), f.medio(), suma ? f.nosDebe() : BigDecimal.ZERO, suma ? BigDecimal.ZERO : f.nosDebe().negate(),
                    socio.isEsDueno() ? null : saldo, f.usuario(), f.anulado(), f.motivo(), f.comprobanteId()));
        }
        return new CuentaSocioResponse(respuesta(socio, cuentas(), new Totales(cobrado, saldo)), movimientos.reversed());
    }

    @Transactional
    public CuentaSocioResponse registrarMovimiento(Long socioId, MovimientoSocioRequest request, String emailUsuario) {
        Socio socio = obtener(socioId);
        if (socio.isEsDueno()) {
            throw new ValidacionNegocioException(socio.getNombre() + " es dueño: no lleva saldo con la distribuidora");
        }
        String detalle = request.detalle() == null || request.detalle().isBlank() ? null : request.detalle().trim();
        MovimientoSocio m = movimientoRepository.save(new MovimientoSocio(socio, request.fecha(), request.tipo(),
                request.medio(), request.monto(), detalle, usuario(emailUsuario)));
        auditoriaService.registrar(emailUsuario, "Socio", socioId, AccionAuditoria.CREAR,
                socio.getNombre() + ": " + request.tipo().getEtiqueta() + " $" + request.monto() + " (movimiento " + m.getId() + ")");
        return cuenta(socioId);
    }

    /** Adjunta (o reemplaza) el comprobante de un movimiento por transferencia. */
    @Transactional
    public CuentaSocioResponse adjuntarComprobante(Long movimientoId, MultipartFile archivo, String emailUsuario) {
        MovimientoSocio m = movimientoRepository.findById(movimientoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Movimiento no encontrado: " + movimientoId));
        if (m.getMedio() != MovimientoSocio.Medio.TRANSFERENCIA) {
            throw new ValidacionNegocioException("Solo las transferencias llevan comprobante");
        }
        m.setComprobanteId(cobroService.guardarComprobante(archivo));
        auditoriaService.registrar(emailUsuario, "Socio", m.getSocio().getId(), AccionAuditoria.ACTUALIZAR,
                m.getSocio().getNombre() + ": comprobante del movimiento " + movimientoId);
        return cuenta(m.getSocio().getId());
    }

    @Transactional
    public CuentaSocioResponse anularMovimiento(Long movimientoId, String motivo, String emailUsuario) {
        MovimientoSocio m = movimientoRepository.findById(movimientoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Movimiento no encontrado: " + movimientoId));
        if (m.isAnulado()) {
            throw new ConflictoException("El movimiento ya está anulado");
        }
        m.anular(motivo.trim());
        auditoriaService.registrar(emailUsuario, "Socio", m.getSocio().getId(), AccionAuditoria.ACTUALIZAR,
                m.getSocio().getNombre() + ": anulado " + m.getTipo().getEtiqueta() + " $" + m.getMonto() + " — " + motivo.trim());
        return cuenta(m.getSocio().getId());
    }

    private Socio obtener(Long id) {
        return socioRepository.findById(id).orElseThrow(() -> new RecursoNoEncontradoException("Socio no encontrado: " + id));
    }

    private Usuario usuario(String email) {
        return usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + email));
    }

    private Map<Long, List<String>> cuentas() {
        Map<Long, List<String>> cuentas = new HashMap<>();
        for (Object[] f : movimientoRepository.cuentasDeSocios()) {
            cuentas.computeIfAbsent(((Number) f[0]).longValue(), k -> new ArrayList<>()).add((String) f[1]);
        }
        return cuentas;
    }

    private static SocioResponse respuesta(Socio s, Map<Long, List<String>> cuentas, Totales t) {
        return new SocioResponse(s.getId(), s.getNombre(), s.getTelefono(), s.getNotas(), s.isEsDueno(), s.isActivo(),
                cuentas.getOrDefault(s.getId(), List.of()), t.cobrado(), s.isEsDueno() ? BigDecimal.ZERO : t.saldo());
    }

    private static void aplicar(Socio s, SocioRequest r) {
        s.setTelefono(r.telefono() == null || r.telefono().isBlank() ? null : r.telefono().trim());
        s.setNotas(r.notas() == null || r.notas().isBlank() ? null : r.notas().trim());
        s.setEsDueno(r.esDueno());
    }

    private static LocalDateTime fechaHora(Object v) {
        // Hibernate guarda los Instant en UTC en columnas timestamp sin zona: se pasan a la hora local
        // para ordenarlos junto con los movimientos cargados a mano.
        if (v instanceof Timestamp t) return deUtc(t.toLocalDateTime());
        if (v instanceof LocalDateTime l) return deUtc(l);
        if (v instanceof Instant i) return LocalDateTime.ofInstant(i, ZoneId.systemDefault());
        throw new IllegalStateException("Fecha inesperada: " + v);
    }

    private static LocalDateTime deUtc(LocalDateTime utc) {
        return LocalDateTime.ofInstant(utc.toInstant(java.time.ZoneOffset.UTC), ZoneId.systemDefault());
    }

    private static LocalDate fecha(Object v) {
        if (v instanceof java.sql.Date d) return d.toLocalDate();
        if (v instanceof LocalDate l) return l;
        return fechaHora(v).toLocalDate();
    }
}
