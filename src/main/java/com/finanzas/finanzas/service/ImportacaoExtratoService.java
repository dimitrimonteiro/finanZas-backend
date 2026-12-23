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
  if(n.endsWith(".xlsx")||n.endsWith(".xls"))return xlsx(bytes);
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

 List<Item> xlsx(byte[] bytes)throws Exception{
  Map<String,String> parts=new HashMap<>();
  try(var zip=new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(bytes))){
   java.util.zip.ZipEntry e;while((e=zip.getNextEntry())!=null){parts.put(e.getName(),new String(zip.readAllBytes(),StandardCharsets.UTF_8));}}
  if(parts.isEmpty())throw new IllegalArgumentException("Arquivo Excel inválido. Envie .xlsx, OFX ou PDF.");
  List<String> shared=new ArrayList<>();
  String ss=parts.getOrDefault("xl/sharedStrings.xml","");
  Matcher sm=Pattern.compile("(?is)<si>(.*?)</si>").matcher(ss);
  while(sm.find()){StringBuilder t=new StringBuilder();Matcher tm=Pattern.compile("(?is)<t[^>]*>(.*?)</t>").matcher(sm.group(1));while(tm.find())t.append(tm.group(1));shared.add(unescape(t.toString()));}
  String sheet=parts.entrySet().stream().filter(e->e.getKey().matches("xl/worksheets/sheet\\d+\\.xml")).map(Map.Entry::getValue).findFirst().orElse("");
  List<List<String>> rows=new ArrayList<>();
  Matcher rm=Pattern.compile("(?is)<row[^>]*>(.*?)</row>").matcher(sheet);
  while(rm.find()){List<String> cells=new ArrayList<>();Matcher cm=Pattern.compile("(?is)<c\\b([^>]*)>(.*?)</c>").matcher(rm.group(1));
   while(cm.find()){String attrs=cm.group(1),inner=cm.group(2);String val="";
    Matcher tm=Pattern.compile("(?is)\\bt=\"([^\"]+)\"").matcher(attrs);String tipoCelula=tm.find()?tm.group(1):"";
    Matcher vm=Pattern.compile("(?is)<v>(.*?)</v>").matcher(inner);Matcher im=Pattern.compile("(?is)<t[^>]*>(.*?)</t>").matcher(inner);
    if("s".equals(tipoCelula)&&vm.find()){int i=Integer.parseInt(vm.group(1).trim());val=i<shared.size()?shared.get(i):"";}
    else if(im.find())val=unescape(im.group(1));
    else if(vm.find())val=vm.group(1).trim();
    cells.add(val.trim());}
   if(!cells.isEmpty())rows.add(cells);}
  List<Item> out=new ArrayList<>();int start=0;int cData=0,cDesc=1,cValor=2,cTipo=-1;
  if(!rows.isEmpty()){List<String> h=rows.get(0).stream().map(x->x.toLowerCase()).toList();
   if(h.stream().anyMatch(x->x.contains("data")||x.contains("valor")||x.contains("descri"))){start=1;
    for(int i=0;i<h.size();i++){String x=h.get(i);if(x.contains("data"))cData=i;else if(x.contains("descri")||x.contains("histor")||x.contains("lan"))cDesc=i;else if(x.contains("valor")||x.contains("montante"))cValor=i;else if(x.contains("tipo"))cTipo=i;}}}
  for(int r=start;r<rows.size();r++){List<String> c=rows.get(r);if(c.size()<=Math.max(cData,Math.max(cDesc,cValor)))continue;
   LocalDate d=parseData(c.get(cData));if(d==null)continue;
   BigDecimal v=parseValor(c.get(cValor));if(v==null||v.signum()==0)continue;
   if(cTipo>=0&&c.size()>cTipo){String t=c.get(cTipo).toLowerCase();if(t.contains("sa")||t.contains("deb")||t.contains("desp"))v=v.abs().negate();else if(t.contains("ent")||t.contains("cred")||t.contains("rec"))v=v.abs();}
   out.add(item(v,c.get(cDesc),d,""));}
  if(out.isEmpty())throw new IllegalArgumentException("Não encontrei lançamentos no Excel. Use colunas Data, Descrição e Valor.");
  return out;}
 String unescape(String s){return s.replace("&amp;","&").replace("&lt;","<").replace("&gt;",">").replace("&quot;","\"");}
 LocalDate parseData(String s){s=s.trim();try{
   if(s.matches("\\d{4}-\\d{2}-\\d{2}.*"))return LocalDate.parse(s.substring(0,10));
   Matcher m=Pattern.compile("(\\d{1,2})[/-](\\d{1,2})[/-](\\d{2,4})").matcher(s);
   if(m.find()){int y=Integer.parseInt(m.group(3));if(y<100)y+=2000;return LocalDate.of(y,Integer.parseInt(m.group(2)),Integer.parseInt(m.group(1)));}
   double serial=Double.parseDouble(s);if(serial>20000)return LocalDate.of(1899,12,30).plusDays((long)serial);
  }catch(Exception e){}return null;}
 BigDecimal parseValor(String s){try{s=s.trim().replace("R$","").replace(" ","");
   if(s.contains(","))s=s.replace(".","").replace(",",".");
   return new BigDecimal(s);}catch(Exception e){return null;}}
}
