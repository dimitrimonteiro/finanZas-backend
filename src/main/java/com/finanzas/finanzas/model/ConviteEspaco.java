package com.finanzas.finanzas.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Single-use invite to a shared space. The plaintext code is returned once,
 * at creation, and only its SHA-256 hash is stored, so a database leak does
 * not hand out join codes. {@code emailConvidado} is optional: when set,
 * only an account whose JWT e-mail matches it can accept; when null, anyone
 * holding the code can.
 */
@Entity
@Table(name = "convite_espaco")
public class ConviteEspaco {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "espaco_id", nullable = false)
    private Long espacoId;

    @Column(name = "email_convidado")
    private String emailConvidado;

    @Column(name = "codigo_hash", nullable = false, unique = true, length = 64)
    private String codigoHash;

    @Column(name = "criado_por_user_id", nullable = false)
    private String criadoPorUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private StatusConvite status = StatusConvite.PENDENTE;

    @Column(name = "expira_em", nullable = false)
    private LocalDateTime expiraEm;

    @Column(name = "aceito_por_user_id")
    private String aceitoPorUserId;

    @Column(name = "aceito_em")
    private LocalDateTime aceitoEm;

    @Column(name = "criado_em", updatable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();

    public ConviteEspaco() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getEspacoId() { return espacoId; }
    public void setEspacoId(Long espacoId) { this.espacoId = espacoId; }

    public String getEmailConvidado() { return emailConvidado; }
    public void setEmailConvidado(String emailConvidado) { this.emailConvidado = emailConvidado; }

    public String getCodigoHash() { return codigoHash; }
    public void setCodigoHash(String codigoHash) { this.codigoHash = codigoHash; }

    public String getCriadoPorUserId() { return criadoPorUserId; }
    public void setCriadoPorUserId(String criadoPorUserId) { this.criadoPorUserId = criadoPorUserId; }

    public StatusConvite getStatus() { return status; }
    public void setStatus(StatusConvite status) { this.status = status; }

    public LocalDateTime getExpiraEm() { return expiraEm; }
    public void setExpiraEm(LocalDateTime expiraEm) { this.expiraEm = expiraEm; }

    public String getAceitoPorUserId() { return aceitoPorUserId; }
    public void setAceitoPorUserId(String aceitoPorUserId) { this.aceitoPorUserId = aceitoPorUserId; }

    public LocalDateTime getAceitoEm() { return aceitoEm; }
    public void setAceitoEm(LocalDateTime aceitoEm) { this.aceitoEm = aceitoEm; }

    public LocalDateTime getCriadoEm() { return criadoEm; }
    public void setCriadoEm(LocalDateTime criadoEm) { this.criadoEm = criadoEm; }
}
