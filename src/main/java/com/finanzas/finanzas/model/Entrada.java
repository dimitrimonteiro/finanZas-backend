package com.finanzas.finanzas.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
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
public class Entrada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Size(max = 255, message = "deve ter no máximo 255 caracteres")
    private String descricao;
    @NotNull(message = "é obrigatório")
    @DecimalMin(value = "0.01", message = "deve ser maior que zero")
    @DecimalMax(value = "999999999.99", message = "acima do máximo permitido")
    @Digits(integer = 9, fraction = 2, message = "deve ter no máximo 2 casas decimais")
    private BigDecimal valor;
    @NotNull(message = "é obrigatório")
    private LocalDate data;
    private boolean salario;
    @Pattern(regexp = "salario|freelance|investimento|presente|reembolso|outros", message = "valor inválido")
    private String categoria = "outros";
    private Long recorrenteId;
    /**
     * When the record was created (server clock), as opposed to {@code data},
     * the user-chosen transaction date. Read-only in JSON and never updated,
     * so clients cannot forge it; rows created before this column existed
     * have {@code null} and are treated as the oldest. Used to find the most
     * recent transaction across entradas/saidas for the undo endpoint.
     */
    @Column(name = "criado_em", updatable = false)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private LocalDateTime criadoEm = LocalDateTime.now();
    private String userId;
    /**
     * Optional shared space: {@code null} = personal record of {@code userId};
     * a value = shared with every member of that space (see
     * {@code EspacoCompartilhado}). {@code userId} keeps who created it.
     */
    private Long espacoId;

    public Entrada() {}

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getDescricao() {
        return descricao;
    }

    public void setDescricao(String descricao) {
        this.descricao = descricao;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public void setValor(BigDecimal valor) {
        this.valor = valor;
    }

    public LocalDate getData() {
        return data;
    }

    public void setData(LocalDate data) {
        this.data = data;
    }

    public boolean isSalario() {
        return salario;
    }

    public void setSalario(boolean salario) {
        this.salario = salario;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public Long getRecorrenteId() { return recorrenteId; }

    public void setRecorrenteId(Long recorrenteId) { this.recorrenteId = recorrenteId; }

    public String getCategoria() { return categoria; }

    public void setCategoria(String categoria) { this.categoria = categoria; }

    public LocalDateTime getCriadoEm() { return criadoEm; }

    public void setCriadoEm(LocalDateTime criadoEm) { this.criadoEm = criadoEm; }
    public Long getEspacoId() { return espacoId; }

    public void setEspacoId(Long espacoId) { this.espacoId = espacoId; }
}
