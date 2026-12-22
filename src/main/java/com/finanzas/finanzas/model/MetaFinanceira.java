package com.finanzas.finanzas.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Column;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Data
@Getter
@Setter
public class MetaFinanceira {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "é obrigatório")
    @Size(max = 100, message = "deve ter no máximo 100 caracteres")
    private String nomeMeta;

    @NotNull(message = "é obrigatório")
    @DecimalMin(value = "0.01", message = "deve ser maior que zero")
    @DecimalMax(value = "999999999.99", message = "acima do máximo permitido")
    @Digits(integer = 9, fraction = 2, message = "deve ter no máximo 2 casas decimais")
    private BigDecimal valorObjetivo;

    @DecimalMin(value = "0.00", message = "não pode ser negativo")
    @DecimalMax(value = "999999999.99", message = "acima do máximo permitido")
    @Digits(integer = 9, fraction = 2, message = "deve ter no máximo 2 casas decimais")
    private BigDecimal valorAtual;

    @NotNull(message = "é obrigatório")
    private LocalDate dataLimite;

    @Pattern(regexp = "viagem|reserva|compra|investimento|outros", message = "valor inválido")
    private String categoria;

    private String userId;
    /**
     * Optional shared space: {@code null} = personal record of {@code userId};
     * a value = shared with every member of that space (see
     * {@code EspacoCompartilhado}). {@code userId} keeps who created it.
     */
    private Long espacoId;

    @Column(name = "criado_em", updatable = false)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private LocalDateTime criadoEm = LocalDateTime.now();

    public MetaFinanceira() {}

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNomeMeta() {
        return nomeMeta;
    }

    public void setNomeMeta(String nomeMeta) {
        this.nomeMeta = nomeMeta;
    }

    public BigDecimal getValorObjetivo() {
        return valorObjetivo;
    }

    public void setValorObjetivo(BigDecimal valorObjetivo) {
        this.valorObjetivo = valorObjetivo;
    }

    public BigDecimal getValorAtual() {
        return valorAtual;
    }

    public void setValorAtual(BigDecimal valorAtual) {
        this.valorAtual = valorAtual;
    }

    public LocalDate getDataLimite() {
        return dataLimite;
    }

    public void setDataLimite(LocalDate dataLimite) {
        this.dataLimite = dataLimite;
    }

    public String getCategoria() {
        return categoria;
    }

    public void setCategoria(String categoria) {
        this.categoria = categoria;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public LocalDateTime getCriadoEm() {
        return criadoEm;
    }

    public void setCriadoEm(LocalDateTime criadoEm) {
        this.criadoEm = criadoEm;
    }
    public Long getEspacoId() { return espacoId; }

    public void setEspacoId(Long espacoId) { this.espacoId = espacoId; }
}
