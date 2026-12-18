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
import java.time.LocalDateTime;

@Entity
@Data
@Getter
@Setter
public class RecorrenteTransacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "é obrigatório")
    @Size(max = 100, message = "deve ter no máximo 100 caracteres")
    private String descricao;

    @NotNull(message = "é obrigatório")
    @DecimalMin(value = "0.01", message = "deve ser maior que zero")
    @DecimalMax(value = "999999999.99", message = "acima do máximo permitido")
    @Digits(integer = 9, fraction = 2, message = "deve ter no máximo 2 casas decimais")
    private BigDecimal valor;

    @NotNull(message = "é obrigatório")
    @Pattern(regexp = "entrada|saida", message = "valor inválido")
    private String tipoTransacao;

    @Pattern(regexp = "moradia|alimentacao|transporte|lazer|saude|educacao|assinaturas|outros", message = "valor inválido")
    private String categoriaSaida = "outros";

    @Pattern(regexp = "fixa|variável", message = "valor inválido")
    private String tipoSaida;

    private Boolean salario = false;

    @NotNull(message = "é obrigatório")
    @Min(value = 1, message = "deve ser no mínimo 1")
    @Max(value = 28, message = "deve ser no máximo 28")
    private Integer diaVencimento;

    private Boolean ativa = true;

    private String userId;

    @Column(name = "criado_em", updatable = false)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private LocalDateTime criadoEm = LocalDateTime.now();

    public RecorrenteTransacao() {}

    public Long getId() { return id; }

    public void setId(Long id) { this.id = id; }

    public String getDescricao() { return descricao; }

    public void setDescricao(String descricao) { this.descricao = descricao; }

    public BigDecimal getValor() { return valor; }

    public void setValor(BigDecimal valor) { this.valor = valor; }

    public String getTipoTransacao() { return tipoTransacao; }

    public void setTipoTransacao(String tipoTransacao) { this.tipoTransacao = tipoTransacao; }

    public String getTipoSaida() { return tipoSaida; }

    public void setTipoSaida(String tipoSaida) { this.tipoSaida = tipoSaida; }

    public Boolean getSalario() { return salario; }

    public void setSalario(Boolean salario) { this.salario = salario; }

    public Integer getDiaVencimento() { return diaVencimento; }

    public void setDiaVencimento(Integer diaVencimento) { this.diaVencimento = diaVencimento; }

    public Boolean getAtiva() { return ativa; }

    public void setAtiva(Boolean ativa) { this.ativa = ativa; }

    public String getUserId() { return userId; }

    public void setUserId(String userId) { this.userId = userId; }

    public LocalDateTime getCriadoEm() { return criadoEm; }

    public void setCriadoEm(LocalDateTime criadoEm) { this.criadoEm = criadoEm; }

    public String getCategoriaSaida() { return categoriaSaida; }

    public void setCategoriaSaida(String categoriaSaida) { this.categoriaSaida = categoriaSaida; }
}