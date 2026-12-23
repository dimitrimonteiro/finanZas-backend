package com.finanzas.finanzas.dto;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
public record RelatorioMensalResponse(String mes, InsightsResponse resumo, List<Meta> metas, List<CartaoResumo> cartoes, ProjecaoResponse projecao) {
 public record Meta(String nome, BigDecimal objetivo, BigDecimal atual, BigDecimal percentual, BigDecimal aportesMes, LocalDate dataLimite) {}
 public record CartaoResumo(String nome, BigDecimal limite, BigDecimal faturaMes, BigDecimal parcelasFuturas, int quantidadeParcelasFuturas, BigDecimal limiteDisponivel, int diaFechamento, int diaVencimento) {}
}
