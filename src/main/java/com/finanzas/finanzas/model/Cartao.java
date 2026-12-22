package com.finanzas.finanzas.model;
import jakarta.persistence.*;import jakarta.validation.constraints.*;import lombok.Data;import java.math.BigDecimal;
@Entity @Data public class Cartao{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @NotBlank @Size(max=60) private String nome;
 @NotNull @DecimalMin("0.01") @Digits(integer=9,fraction=2) private BigDecimal limite;
 @NotNull @Min(1) @Max(28) private Integer diaFechamento;
 @NotNull @Min(1) @Max(28) private Integer diaVencimento;
 private String userId;
}
