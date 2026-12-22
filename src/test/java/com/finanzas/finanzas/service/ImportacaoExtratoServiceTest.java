package com.finanzas.finanzas.service;
import org.junit.jupiter.api.Test;import java.nio.charset.StandardCharsets;import static org.junit.jupiter.api.Assertions.*;
class ImportacaoExtratoServiceTest{
 ImportacaoExtratoService s=new ImportacaoExtratoService();
 @Test void ofx()throws Exception{String x="<OFX><STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261210120000<TRNAMT>-50.00<FITID>1<MEMO>Mercado</STMTTRN><STMTTRN><DTPOSTED>20261205<TRNAMT>1000.00<MEMO>Salario</STMTTRN></OFX>";
  var r=s.analisar("x.ofx",x.getBytes(StandardCharsets.UTF_8));assertEquals(2,r.size());assertEquals("saida",r.get(0).tipo());assertEquals("alimentacao",r.get(0).categoria());assertEquals("entrada",r.get(1).tipo());}
 @Test void pdfTextoViaHeuristica()throws Exception{
  // PDF sintético mínimo com texto
  String content="BT /F1 12 Tf 50 750 Td (10/12/2026 MERCADO CENTRAL 50,00) Tj ET";
  String pdf="%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 612 792]/Contents 4 0 R/Resources<</Font<</F1 5 0 R>>>>>>endobj\n4 0 obj<</Length "+content.length()+">>stream\n"+content+"\nendstream endobj\n5 0 obj<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>endobj\ntrailer<</Root 1 0 R>>\n%%EOF";
  var r=s.analisar("fatura.pdf",pdf.getBytes(StandardCharsets.UTF_8));assertEquals(1,r.size());assertEquals("saida",r.get(0).tipo());}
}
