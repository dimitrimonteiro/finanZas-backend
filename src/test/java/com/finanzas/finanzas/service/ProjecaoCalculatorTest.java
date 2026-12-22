package com.finanzas.finanzas.service;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class ProjecaoCalculatorTest {
  @Test void projetaFuturoComRecorrenciaESaldoAcumulado(){
    var r=ProjecaoCalculator.calcular(LocalDate.of(2026,12,22),3,
      List.of(new ProjecaoCalculator.Lanc(LocalDate.of(2026,12,5),new BigDecimal("5000")),
              new ProjecaoCalculator.Lanc(LocalDate.of(2027,1,5),new BigDecimal("1000"))),
      List.of(new ProjecaoCalculator.Lanc(LocalDate.of(2026,12,10),new BigDecimal("2000")),
              new ProjecaoCalculator.Lanc(LocalDate.of(2027,1,10),new BigDecimal("500"))),
      List.of(new ProjecaoCalculator.Recorrente("saida",new BigDecimal("1500"),10),
              new ProjecaoCalculator.Recorrente("entrada",new BigDecimal("5000"),5)));
    assertEquals(new BigDecimal("3000.00"),r.saldoAtual());
    // jan: 1000 lançado + 5000 recorrente; saída 500 lançado (recorrente já lançado não duplica)
    assertEquals(new BigDecimal("6000.00"),r.meses().get(1).totalEntradas());
    assertEquals(new BigDecimal("500.00"),r.meses().get(1).totalSaidas());
    assertEquals(new BigDecimal("8500.00"),r.meses().get(1).saldoAcumulado());
    // fev: só recorrências
    assertEquals(new BigDecimal("3500.00"),r.meses().get(2).saldoMes());
    assertEquals("projetado",r.meses().get(2).tipo());
  }
}
