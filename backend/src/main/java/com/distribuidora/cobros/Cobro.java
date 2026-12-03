package com.distribuidora.cobros;

import com.distribuidora.clientes.Cliente;
import com.distribuidora.core.usuario.Usuario;
import com.distribuidora.pedidos.Pedido;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Pago de un cliente. No se borra nunca: si estuvo mal, se anula entero o una de sus partes (y deja de
 * contar en el saldo). total = lo vigente; anulado = todas sus partes anuladas.
 */
@Entity
@Table(name = "cobros")
public class Cobro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id")
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pedido_id")
    private Pedido pedido;

    /** Quién cobró. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(nullable = false)
    private Instant fecha = Instant.now();

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @Column(length = 500)
    private String observaciones;

    @Column(nullable = false)
    private boolean anulado;

    @Column(name = "motivo_anulacion", length = 300)
    private String motivoAnulacion;

    @Column(name = "fecha_anulacion")
    private Instant fechaAnulacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "anulado_por_id")
    private Usuario anuladoPor;

    @OneToMany(mappedBy = "cobro", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MedioCobro> medios = new ArrayList<>();

    protected Cobro() {
    }

    public Cobro(Cliente cliente, Pedido pedido, Usuario usuario, String observaciones) {
        this.cliente = cliente;
        this.pedido = pedido;
        this.usuario = usuario;
        this.observaciones = observaciones;
    }

    public void agregarMedio(TipoMedio tipo, BigDecimal monto, CuentaDestino cuenta) {
        medios.add(new MedioCobro(this, tipo, monto, cuenta));
        total = total.add(monto);
    }

    /** Anula lo que quedaba vigente: cada parte queda anulada con el mismo motivo. */
    public void anular(String motivo, Usuario usuario) {
        medios.stream().filter(m -> !m.isAnulado()).forEach(m -> m.anular(motivo, usuario));
        marcarAnulado(motivo, usuario);
    }

    /** Anula una sola parte: baja el total; si era la última vigente, queda anulado el cobro entero. */
    public void anularMedio(MedioCobro medio, String motivo, Usuario usuario) {
        medio.anular(motivo, usuario);
        if (medios.stream().allMatch(MedioCobro::isAnulado)) {
            marcarAnulado(motivo, usuario);
        } else {
            total = total.subtract(medio.getMonto());
        }
    }

    private void marcarAnulado(String motivo, Usuario usuario) {
        this.anulado = true;
        this.motivoAnulacion = motivo;
        this.fechaAnulacion = Instant.now();
        this.anuladoPor = usuario;
    }

    public Long getId() { return id; }
    public Cliente getCliente() { return cliente; }
    public Pedido getPedido() { return pedido; }
    public Usuario getUsuario() { return usuario; }
    public Instant getFecha() { return fecha; }
    public BigDecimal getTotal() { return total; }
    public String getObservaciones() { return observaciones; }
    public boolean isAnulado() { return anulado; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public Instant getFechaAnulacion() { return fechaAnulacion; }
    public Usuario getAnuladoPor() { return anuladoPor; }
    public List<MedioCobro> getMedios() { return medios; }
}
