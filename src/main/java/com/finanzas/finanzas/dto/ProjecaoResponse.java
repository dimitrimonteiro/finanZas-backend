package com.finanzas.finanzas.dto;
import java.math.BigDecimal;
import java.util.List;
public record ProjecaoResponse(BigDecimal saldoAtual, List<Mes> meses) {
  public record Mes(String mes, String tipo, BigDecimal entradasRealizadas, BigDecimal entradasProjetadas,
    BigDecimal saidasRealizadas, BigDecimal saidasProjetadas, BigDecimal totalEntradas, BigDecimal totalSaidas,
    BigDecimal saldoMes, BigDecimal saldoAcumulado) {}
}
