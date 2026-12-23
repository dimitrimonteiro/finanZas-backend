package com.finanzas.finanzas.controller;
import com.finanzas.finanzas.model.*;import com.finanzas.finanzas.repository.*;import com.finanzas.finanzas.security.UsuarioAtual;import com.finanzas.finanzas.service.AssinaturaService;import com.finanzas.finanzas.service.ImportacaoExtratoService;import com.finanzas.finanzas.service.ImportacaoExtratoService.Item;
import org.springframework.http.*;import org.springframework.transaction.annotation.Transactional;import org.springframework.web.bind.annotation.*;import org.springframework.web.multipart.MultipartFile;import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;import java.time.LocalDate;import java.util.*;
@RestController public class ImportacaoExtratoController{
 private final ImportacaoExtratoService svc;private final EntradaRepository entradas;private final SaidaRepository saidas;private final AssinaturaService assinaturas;
 public ImportacaoExtratoController(ImportacaoExtratoService s,EntradaRepository e,SaidaRepository sa,AssinaturaService a){svc=s;entradas=e;saidas=sa;assinaturas=a;}
 private void exigirPro(){assinaturas.exigirPro(UsuarioAtual.uid(),UsuarioAtual.email(),"Importação OFX/PDF");}
 public record Preview(List<Item> itens,int total,int duplicadas){}
 public record Confirmar(List<Item> itens){}
 public record Resultado(int importadas,int duplicadasIgnoradas){}
 @PostMapping(value="/api/import/extrato/preview",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
 public Preview preview(@RequestParam("file") MultipartFile file){
  exigirPro();
  if(file==null||file.isEmpty()||file.getSize()>5L*1024*1024)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Envie OFX/PDF até 5 MB.");
  try{List<Item> itens=marcarDuplicadas(svc.analisar(file.getOriginalFilename(),file.getBytes()));
   return new Preview(itens,itens.size(),(int)itens.stream().filter(Item::duplicada).count());
  }catch(ResponseStatusException e){throw e;}catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,e.getMessage());}}
 @Transactional @PostMapping("/api/import/extrato/confirmar")
 public Resultado confirmar(@RequestBody Confirmar req){
  exigirPro();
  if(req==null||req.itens()==null||req.itens().isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Nada para importar.");
  String uid=UsuarioAtual.uid();Set<String> existentes=chavesExistentes(uid);int imp=0,dup=0;
  for(Item i:req.itens()){validar(i);String chave=chave(i.tipo(),i.data(),i.valor(),i.descricao());
   if(existentes.contains(chave)){dup++;continue;}existentes.add(chave);
   if("entrada".equals(i.tipo())){Entrada e=new Entrada();e.setDescricao(i.descricao());e.setCategoria(catEntrada(i.categoria()));e.setSalario("salario".equals(e.getCategoria()));e.setValor(i.valor());e.setData(i.data());e.setUserId(uid);entradas.save(e);}
   else{Saida s=new Saida();s.setDescricao(i.descricao());s.setCategoria(catSaida(i.categoria()));s.setTipo("variável");s.setValor(i.valor());s.setData(i.data());s.setUserId(uid);saidas.save(s);}imp++;}
  return new Resultado(imp,dup);}
 List<Item> marcarDuplicadas(List<Item> itens){Set<String> ex=chavesExistentes(UsuarioAtual.uid());Set<String> vistos=new HashSet<>();
  return itens.stream().map(i->{String c=chave(i.tipo(),i.data(),i.valor(),i.descricao());boolean d=ex.contains(c)||!vistos.add(c);
   return new Item(i.tipo(),i.descricao(),i.categoria(),i.valor(),i.data(),i.idExterno(),d);}).toList();}
 Set<String> chavesExistentes(String uid){Set<String> s=new HashSet<>();
  entradas.findByUserId(uid).forEach(e->s.add(chave("entrada",e.getData(),e.getValor(),e.getDescricao())));
  saidas.findByUserId(uid).forEach(e->s.add(chave("saida",e.getData(),e.getValor(),e.getDescricao())));return s;}
 String chave(String t,LocalDate d,BigDecimal v,String desc){return t+"|"+d+"|"+(v==null?"":v.stripTrailingZeros().toPlainString())+"|"+(desc==null?"":desc.trim().toLowerCase());}
 void validar(Item i){if(i==null||i.data()==null||i.valor()==null||i.valor().signum()<=0||!("entrada".equals(i.tipo())||"saida".equals(i.tipo())))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Item inválido na importação.");}
 String catEntrada(String c){return Set.of("salario","freelance","investimento","presente","reembolso","outros").contains(c)?c:"outros";}
 String catSaida(String c){return Set.of("moradia","alimentacao","transporte","lazer","saude","educacao","assinaturas","outros","metas").contains(c)?c:"outros";}
}
