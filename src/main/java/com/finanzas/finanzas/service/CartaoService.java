package com.finanzas.finanzas.service;
import com.finanzas.finanzas.model.*;import java.math.*;import java.time.*;import java.util.*;
public final class CartaoService{
 private CartaoService(){}
 public static LocalDate vencimentoFatura(Cartao c,LocalDate compra){
  YearMonth ym=YearMonth.from(compra);
  if(compra.getDayOfMonth()>c.getDiaFechamento()) ym=ym.plusMonths(1);
  LocalDate v=ym.atDay(Math.min(c.getDiaVencimento(),ym.lengthOfMonth()));
  if(!v.isAfter(compra)) v=v.plusMonths(1);
  return v;
 }
 public static List<Saida> gerarParcelas(Cartao c,String descricao,BigDecimal total,int parcelas,LocalDate compra,String categoria,String userId){
  String compraId=UUID.randomUUID().toString();
  BigDecimal base=total.divide(BigDecimal.valueOf(parcelas),2,RoundingMode.DOWN);
  BigDecimal resto=total.subtract(base.multiply(BigDecimal.valueOf(parcelas)));
  LocalDate primeiro=vencimentoFatura(c,compra);
  List<Saida> out=new ArrayList<>();
  for(int i=0;i<parcelas;i++){
   Saida s=new Saida();s.setDescricao(descricao+(parcelas>1?" ("+(i+1)+"/"+parcelas+")":""));
   s.setValor(i==parcelas-1?base.add(resto):base);s.setData(primeiro.plusMonths(i));
   s.setCategoria(categoria==null?"outros":categoria);s.setTipo("variável");s.setUserId(userId);
   s.setCartaoId(c.getId());s.setParcelaAtual(i+1);s.setTotalParcelas(parcelas);s.setCompraCartaoId(compraId);
   out.add(s);
  }
  return out;
 }
}
