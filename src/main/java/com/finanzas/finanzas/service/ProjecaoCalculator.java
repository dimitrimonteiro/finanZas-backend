package com.finanzas.finanzas.service;
import com.finanzas.finanzas.dto.ProjecaoResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
public final class ProjecaoCalculator {
  public record Lanc(LocalDate data, BigDecimal valor) {}
  public record Recorrente(String tipo, BigDecimal valor, int dia) {}
  private ProjecaoCalculator(){}
  private static BigDecimal m(BigDecimal v){return v.setScale(2,RoundingMode.HALF_UP);}
  public static ProjecaoResponse calcular(LocalDate hoje,int meses,List<Lanc> entradas,List<Lanc> saidas,List<Recorrente> recorrentes){
    BigDecimal saldoAtual=BigDecimal.ZERO;
    for(Lanc l:entradas) if(!l.data().isAfter(hoje)) saldoAtual=saldoAtual.add(l.valor());
    for(Lanc l:saidas) if(!l.data().isAfter(hoje)) saldoAtual=saldoAtual.subtract(l.valor());
    BigDecimal acumulado=saldoAtual;
    List<ProjecaoResponse.Mes> out=new ArrayList<>();
    YearMonth inicio=YearMonth.from(hoje);
    for(int i=0;i<meses;i++){
      YearMonth ym=inicio.plusMonths(i);
      BigDecimal er=BigDecimal.ZERO,ep=BigDecimal.ZERO,sr=BigDecimal.ZERO,sp=BigDecimal.ZERO;
      for(Lanc l:entradas) if(YearMonth.from(l.data()).equals(ym)){ if(l.data().isAfter(hoje)) ep=ep.add(l.valor()); else er=er.add(l.valor()); }
      for(Lanc l:saidas) if(YearMonth.from(l.data()).equals(ym)){ if(l.data().isAfter(hoje)) sp=sp.add(l.valor()); else sr=sr.add(l.valor()); }
      // Recorrências: meses futuros inteiros; no mês atual só as que ainda vencem
      // e ainda não foram geradas (geração cria lançamento com data do vencimento,
      // então vencimento futuro sem lançamento correspondente é projeção).
      for(Recorrente r:recorrentes){
        LocalDate venc=ym.atDay(Math.min(r.dia(),ym.lengthOfMonth()));
        if(!venc.isAfter(hoje)) continue;
        boolean jaLancado = ("entrada".equals(r.tipo())?entradas:saidas).stream()
          .anyMatch(l->l.data().equals(venc)&&l.valor().compareTo(r.valor())==0);
        if(jaLancado) continue;
        if("entrada".equals(r.tipo())) ep=ep.add(r.valor()); else sp=sp.add(r.valor());
      }
      BigDecimal te=er.add(ep), ts=sr.add(sp), saldoMes=te.subtract(ts);
      // Acumulado parte do saldo de hoje: no mês atual só soma o projetado restante.
      acumulado = acumulado.add(i==0 ? ep.subtract(sp) : saldoMes);
      out.add(new ProjecaoResponse.Mes(ym.toString(), i==0?"atual":"projetado", m(er),m(ep),m(sr),m(sp),m(te),m(ts),m(saldoMes),m(acumulado)));
    }
    return new ProjecaoResponse(m(saldoAtual),out);
  }
}
