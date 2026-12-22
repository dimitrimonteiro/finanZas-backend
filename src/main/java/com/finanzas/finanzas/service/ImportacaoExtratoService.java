package com.finanzas.finanzas.service;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;import java.nio.charset.StandardCharsets;import java.time.LocalDate;import java.time.format.DateTimeFormatter;import java.util.*;import java.util.regex.*;
@Service public class ImportacaoExtratoService{
 public record Item(String tipo,String descricao,String categoria,BigDecimal valor,LocalDate data,String idExterno,boolean duplicada){}
 public List<Item> analisar(String nome,byte[] bytes)throws Exception{
  String n=nome==null?"":nome.toLowerCase();
  if(n.endsWith(".pdf")||startsPdf(bytes))return pdf(bytes);
  return ofx(new String(bytes,StandardCharsets.UTF_8));
 }
 boolean startsPdf(byte[] b){return b.length>4&&b[0]=='%'&&b[1]=='P';}
 List<Item> ofx(String s){List<Item> out=new ArrayList<>();Matcher m=Pattern.compile("(?is)<STMTTRN>(.*?)</STMTTRN>").matcher(s);
  while(m.find()){String b=m.group(1);String amt=tag(b,"TRNAMT"),dt=tag(b,"DTPOSTED"),memo=tag(b,"MEMO");if(memo.isBlank())memo=tag(b,"NAME");String fit=tag(b,"FITID");
   if(amt.isBlank()||dt.length()<8)continue;BigDecimal v=new BigDecimal(amt.replace(",","."));LocalDate d=LocalDate.parse(dt.substring(0,8),DateTimeFormatter.BASIC_ISO_DATE);
   out.add(item(v,memo,d,fit));}
  if(out.isEmpty())throw new IllegalArgumentException("Nenhuma transação encontrada no OFX.");return out;}
 String tag(String b,String t){Matcher m=Pattern.compile("(?is)<"+t+">([^<\\r\\n]+)").matcher(b);return m.find()?m.group(1).trim():"";}
 List<Item> pdf(byte[] bytes)throws Exception{String text;try(PDDocument doc=Loader.loadPDF(bytes)){text=new PDFTextStripper().getText(doc);}
  if(text.isBlank())throw new IllegalArgumentException("PDF sem texto (escaneado). Envie OFX ou PDF do banco.");
  List<Item> out=new ArrayList<>();int ano=LocalDate.now().getYear();
  Pattern p=Pattern.compile("(?m)^(\\d{2})[/-](\\d{2})(?:[/-](\\d{2,4}))?\\s+(.+?)\\s+(-?\\d{1,3}(?:\\.\\d{3})*,\\d{2}|-?\\d+\\.\\d{2})(?:\\s*[DCdc])?\\s*$");
  for(String line:text.split("\\R")){Matcher m=p.matcher(line.trim());if(!m.matches())continue;String desc=m.group(4).trim();
   if(desc.toLowerCase().matches(".*(saldo|total|limite|vencimento).*"))continue;
   int y=m.group(3)==null?ano:Integer.parseInt(m.group(3));if(y<100)y+=2000;
   LocalDate d;try{d=LocalDate.of(y,Integer.parseInt(m.group(2)),Integer.parseInt(m.group(1)));}catch(Exception e){continue;}
   String vs=m.group(5);BigDecimal v=vs.contains(",")?new BigDecimal(vs.replace(".","").replace(",",".")):new BigDecimal(vs);
   // Fatura cartão: valor positivo = compra/saída; extrato com sinal negativo também saída. Crédito/pagamento/estorno = entrada.
   boolean credito=desc.toLowerCase().matches(".*(pagamento|estorno|credito|crédito|pix recebido|transferencia recebida|salario|salário).*");
   if(credito)v=v.abs();else if(v.signum()>0)v=v.negate();
   out.add(item(v,desc,d,""));}
  if(out.isEmpty())throw new IllegalArgumentException("Não encontrei lançamentos no PDF. Confira se é fatura/extrato com texto.");return out;}
 Item item(BigDecimal v,String desc,LocalDate d,String fit){boolean entrada=v.signum()>=0;String clean=desc==null||desc.isBlank()?"Lançamento importado":desc.substring(0,Math.min(255,desc.length()));
  return new Item(entrada?"entrada":"saida",clean,categoria(clean,entrada),v.abs(),d,fit,false);}
 String categoria(String d,boolean e){String s=d.toLowerCase();if(e)return s.contains("salario")||s.contains("salário")?"salario":"outros";
  if(s.matches(".*(mercado|supermercado|padaria|restaurante|ifood).*"))return "alimentacao";
  if(s.matches(".*(uber|99|posto|combustivel|metrô|metro|onibus|ônibus).*"))return "transporte";
  if(s.matches(".*(farmacia|farmácia|hospital|clinica|clínica).*"))return "saude";
  if(s.matches(".*(netflix|spotify|amazon|assinatura).*"))return "assinaturas";
  if(s.matches(".*(aluguel|condominio|condomínio|energia|luz|agua|água|internet).*"))return "moradia";
  return "outros";}
}
