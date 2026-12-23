package com.finanzas.finanzas.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/**
 * One subscription row per user (free users may have no row at all).
 * Created by the payment provider webhook / checkout flow; the provider
 * ids are stored so webhooks can be matched back to the user.
 */
@Entity
@Table(name = "assinatura",
        uniqueConstraints = @UniqueConstraint(columnNames = "userId"))
public class Assinatura {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String userId;

    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Plano plano = Plano.PRO;

    @Enumerated(EnumType.STRING)
    private PeriodoAssinatura periodo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusAssinatura status = StatusAssinatura.PENDENTE;

    /** Payment provider, e.g. {@code MERCADO_PAGO}. */
    private String provedor;

    /** Provider subscription id (Mercado Pago preapproval id). */
    private String provedorAssinaturaId;

    private Instant inicio;
    /** End of the paid period; access is kept until here even after cancelling. */
    private Instant fimPeriodoAtual;
    private Instant canceladaEm;
    /** Pro gratuito para sempre (usuário anterior ao lançamento de 01/01/2027). */
    @Column(columnDefinition = "boolean default false")
    private Boolean vitalicio = false;
    private Instant criadoEm;
    private Instant atualizadoEm;

    public Long getId() { return id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public Plano getPlano() { return plano; }
    public void setPlano(Plano plano) { this.plano = plano; }
    public PeriodoAssinatura getPeriodo() { return periodo; }
    public void setPeriodo(PeriodoAssinatura periodo) { this.periodo = periodo; }
    public StatusAssinatura getStatus() { return status; }
    public void setStatus(StatusAssinatura status) { this.status = status; }
    public String getProvedor() { return provedor; }
    public void setProvedor(String provedor) { this.provedor = provedor; }
    public String getProvedorAssinaturaId() { return provedorAssinaturaId; }
    public void setProvedorAssinaturaId(String id) { this.provedorAssinaturaId = id; }
    public Instant getInicio() { return inicio; }
    public void setInicio(Instant inicio) { this.inicio = inicio; }
    public Instant getFimPeriodoAtual() { return fimPeriodoAtual; }
    public void setFimPeriodoAtual(Instant fim) { this.fimPeriodoAtual = fim; }
    public Instant getCanceladaEm() { return canceladaEm; }
    public void setCanceladaEm(Instant canceladaEm) { this.canceladaEm = canceladaEm; }
    public boolean isVitalicio() { return Boolean.TRUE.equals(vitalicio); }
    public void setVitalicio(boolean vitalicio) { this.vitalicio = vitalicio; }
    public Instant getCriadoEm() { return criadoEm; }
    public void setCriadoEm(Instant criadoEm) { this.criadoEm = criadoEm; }
    public Instant getAtualizadoEm() { return atualizadoEm; }
    public void setAtualizadoEm(Instant atualizadoEm) { this.atualizadoEm = atualizadoEm; }
}
