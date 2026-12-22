package com.finanzas.finanzas.service;
import com.finanzas.finanzas.model.*;import org.junit.jupiter.api.Test;import java.math.BigDecimal;import java.time.LocalDate;import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class CartaoServiceTest{
 Cartao cartao(){Cartao c=new Cartao();c.setId(1L);c.setNome("Nu");c.setLimite(new BigDecimal("5000"));c.setDiaFechamento(3);c.setDiaVencimento(10);return c;}
 @Test void compraAntesFechamentoVenceMesmoMes(){assertEquals(LocalDate.of(2026,12,10),CartaoService.vencimentoFatura(cartao(),LocalDate.of(2026,12,2)));}
 @Test void compraDepoisFechamentoVenceMesSeguinte(){assertEquals(LocalDate.of(2027,1,10),CartaoService.vencimentoFatura(cartao(),LocalDate.of(2026,12,22)));}
 @Test void parcelasSomamTotalSemPerderCentavo(){
  List<Saida> p=CartaoService.gerarParcelas(cartao(),"TV",new BigDecimal("1000.00"),3,LocalDate.of(2026,12,22),"outros","u1");
  assertEquals(3,p.size());assertEquals(new BigDecimal("1000.00"),p.stream().map(Saida::getValor).reduce(BigDecimal.ZERO,BigDecimal::add));
  assertEquals(LocalDate.of(2027,1,10),p.get(0).getData());assertEquals(LocalDate.of(2027,3,10),p.get(2).getData());
  assertEquals("TV (1/3)",p.get(0).getDescricao());}
}
