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

import java.time.LocalDateTime;

/**
 * Membership of one Firebase user in one {@link EspacoCompartilhado}.
 * {@code email}/{@code nome} are snapshots of the JWT claims at join time,
 * only for display in the member list (there is no user table to join).
 */
@Entity
@Table(name = "membro_espaco",
        uniqueConstraints = @UniqueConstraint(columnNames = {"espaco_id", "user_id"}))
public class MembroEspaco {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "espaco_id", nullable = false)
    private Long espacoId;

    @Column(name = "user_id", nullable = false)
    private String userId;

    private String email;

    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PapelEspaco papel;

    @Column(name = "entrou_em", updatable = false)
    private LocalDateTime entrouEm = LocalDateTime.now();

    public MembroEspaco() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getEspacoId() { return espacoId; }
    public void setEspacoId(Long espacoId) { this.espacoId = espacoId; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getNome() { return nome; }
    public void setNome(String nome) { this.nome = nome; }

    public PapelEspaco getPapel() { return papel; }
    public void setPapel(PapelEspaco papel) { this.papel = papel; }

    public LocalDateTime getEntrouEm() { return entrouEm; }
    public void setEntrouEm(LocalDateTime entrouEm) { this.entrouEm = entrouEm; }
}
