package com.finanzas.finanzas.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * A shared space (e.g. a couple's joint finances). Records
 * ({@link Entrada}, {@link Saida}, {@link MetaFinanceira}) point at it via
 * an optional {@code espacoId}: {@code null} means personal, a value means
 * visible and editable by every member of that space. The creator of each
 * record stays in its {@code userId} so the couple can tell who recorded
 * what, but access is decided by membership, not by authorship.
 */
@Entity
@Table(name = "espaco_compartilhado")
public class EspacoCompartilhado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "é obrigatório")
    @Size(max = 80, message = "deve ter no máximo 80 caracteres")
    private String nome;

    @Column(name = "dono_user_id", nullable = false)
    private String donoUserId;

    @Column(name = "criado_em", updatable = false)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private LocalDateTime criadoEm = LocalDateTime.now();

    public EspacoCompartilhado() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getNome() { return nome; }
    public void setNome(String nome) { this.nome = nome; }

    public String getDonoUserId() { return donoUserId; }
    public void setDonoUserId(String donoUserId) { this.donoUserId = donoUserId; }

    public LocalDateTime getCriadoEm() { return criadoEm; }
    public void setCriadoEm(LocalDateTime criadoEm) { this.criadoEm = criadoEm; }
}
