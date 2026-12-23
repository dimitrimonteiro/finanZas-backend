package com.finanzas.finanzas.controller;
import com.finanzas.finanzas.model.*;import com.finanzas.finanzas.repository.*;import com.finanzas.finanzas.security.UsuarioAtual;import com.finanzas.finanzas.service.AssinaturaService;import com.finanzas.finanzas.service.CartaoService;
import jakarta.validation.Valid;import jakarta.validation.constraints.*;import org.springframework.http.*;import org.springframework.transaction.annotation.Transactional;import org.springframework.web.bind.annotation.*;import org.springframework.web.server.ResponseStatusException;
import java.math.*;import java.time.*;import java.util.*;
@RestController @RequestMapping("/api/cartoes") public class CartaoController{
 private final CartaoRepository cartoes;private final SaidaRepository saidas;private final AssinaturaService assinaturas;
 public CartaoController(CartaoRepository c,SaidaRepository s,AssinaturaService a){cartoes=c;saidas=s;assinaturas=a;}
 private void exigirPro(){assinaturas.exigirPro(UsuarioAtual.uid(),UsuarioAtual.email(),"Cartões");}
 public record CompraRequest(@NotBlank String descricao,@NotNull @DecimalMin("0.01") BigDecimal valorTotal,@Min(1) @Max(48) int parcelas,LocalDate dataCompra,String categoria){}
 public record CartaoResponse(Long id,String nome,BigDecimal limite,int diaFechamento,int diaVencimento,BigDecimal faturaAtual,LocalDate vencimentoFaturaAtual,BigDecimal proximaFatura,BigDecimal limiteUsado,BigDecimal limiteDisponivel,List<Saida> parcelasFuturas){}
 private CartaoResponse resp(Cartao c){
  LocalDate hoje=LocalDate.now();
  List<Saida> futuras=saidas.findByUserIdAndCartaoIdOrderByDataAsc(c.getUserId(),c.getId()).stream().filter(s->!s.getData().isBefore(hoje)).toList();
  BigDecimal usado=futuras.stream().map(Saida::getValor).reduce(BigDecimal.ZERO,BigDecimal::add);
  LocalDate vencAtual=futuras.isEmpty()?null:futuras.get(0).getData();
  BigDecimal faturaAtual=vencAtual==null?BigDecimal.ZERO:futuras.stream().filter(s->YearMonth.from(s.getData()).equals(YearMonth.from(vencAtual))).map(Saida::getValor).reduce(BigDecimal.ZERO,BigDecimal::add);
  BigDecimal proxima=vencAtual==null?BigDecimal.ZERO:futuras.stream().filter(s->YearMonth.from(s.getData()).equals(YearMonth.from(vencAtual).plusMonths(1))).map(Saida::getValor).reduce(BigDecimal.ZERO,BigDecimal::add);
  return new CartaoResponse(c.getId(),c.getNome(),c.getLimite(),c.getDiaFechamento(),c.getDiaVencimento(),faturaAtual,vencAtual,proxima,usado,c.getLimite().subtract(usado),futuras);
 }
 @GetMapping public List<CartaoResponse> listar(){exigirPro();return cartoes.findByUserId(UsuarioAtual.uid()).stream().map(this::resp).toList();}
 @PostMapping public CartaoResponse criar(@Valid @RequestBody Cartao c){exigirPro();c.setId(null);c.setUserId(UsuarioAtual.uid());return resp(cartoes.save(c));}
 @PutMapping("/{id}") public CartaoResponse atualizar(@PathVariable Long id,@Valid @RequestBody Cartao dados){
  exigirPro();
  Cartao c=cartoes.findByIdAndUserId(id,UsuarioAtual.uid()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
  c.setNome(dados.getNome());c.setLimite(dados.getLimite());c.setDiaFechamento(dados.getDiaFechamento());c.setDiaVencimento(dados.getDiaVencimento());
  return resp(cartoes.save(c));}
 @DeleteMapping("/{id}") @Transactional public ResponseEntity<Void> excluir(@PathVariable Long id){
  exigirPro();
  Cartao c=cartoes.findByIdAndUserId(id,UsuarioAtual.uid()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
  saidas.findByUserIdAndCartaoIdOrderByDataAsc(c.getUserId(),id).stream().filter(s->!s.getData().isBefore(LocalDate.now())).forEach(saidas::delete);
  cartoes.delete(c);return ResponseEntity.noContent().build();}
 @PostMapping("/{id}/compras") @Transactional public CartaoResponse compra(@PathVariable Long id,@Valid @RequestBody CompraRequest r){
  exigirPro();
  Cartao c=cartoes.findByIdAndUserId(id,UsuarioAtual.uid()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
  LocalDate data=r.dataCompra()==null?LocalDate.now():r.dataCompra();
  saidas.saveAll(CartaoService.gerarParcelas(c,r.descricao(),r.valorTotal(),r.parcelas(),data,r.categoria(),c.getUserId()));
  return resp(c);}
}
