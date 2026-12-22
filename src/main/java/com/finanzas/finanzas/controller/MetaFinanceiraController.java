package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.model.MetaFinanceira;
import com.finanzas.finanzas.model.Saida;
import com.finanzas.finanzas.repository.MetaFinanceiraRepository;
import com.finanzas.finanzas.repository.SaidaRepository;
import com.finanzas.finanzas.security.UsuarioAtual;
import com.finanzas.finanzas.service.EspacoService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/metas")
public class MetaFinanceiraController {

    private final MetaFinanceiraRepository metaFinanceiraRepository;
    private final SaidaRepository saidaRepository;
    private final EspacoService espacos;
    private final Clock clock;

    public MetaFinanceiraController(MetaFinanceiraRepository metaFinanceiraRepository,
                                    SaidaRepository saidaRepository,
                                    EspacoService espacos,
                                    Clock clock) {
        this.metaFinanceiraRepository = metaFinanceiraRepository;
        this.saidaRepository = saidaRepository;
        this.espacos = espacos;
        this.clock = clock;
    }

    public record AporteRequest(
            @NotNull(message = "é obrigatório")
            @DecimalMin(value = "0.01", message = "deve ser maior que zero")
            @DecimalMax(value = "999999999.99", message = "acima do máximo permitido")
            @Digits(integer = 9, fraction = 2, message = "deve ter no máximo 2 casas decimais")
            BigDecimal valor,
            LocalDate data,
            String descricao) {}

    @GetMapping
    public List<MetaFinanceira> getAllMetas(@RequestParam(required = false) String escopo,
                                            @RequestParam(required = false) Long espacoId) {
        String userId = UsuarioAtual.uid();
        EspacoService.Consulta consulta = espacos.resolverConsulta(userId, escopo, espacoId);
        return metaFinanceiraRepository.findNoEscopo(userId, consulta.incluiPessoal(), consulta.espacoIds());
    }

    @PostMapping
    public MetaFinanceira createMeta(@Valid @RequestBody MetaFinanceira meta) {
        String userId = UsuarioAtual.uid();
        espacos.validarEspacoOpcional(userId, meta.getEspacoId());
        meta.setId(null);
        meta.setUserId(userId);
        if (meta.getValorAtual() == null) meta.setValorAtual(BigDecimal.ZERO);
        validarProgresso(meta.getValorAtual(), meta.getValorObjetivo());
        return metaFinanceiraRepository.save(meta);
    }

    @PutMapping("/{id}")
    public MetaFinanceira updateMeta(@PathVariable Long id, @Valid @RequestBody MetaFinanceira detalhes) {
        MetaFinanceira meta = buscar(id);
        BigDecimal atual = detalhes.getValorAtual() != null ? detalhes.getValorAtual() : BigDecimal.ZERO;
        validarProgresso(atual, detalhes.getValorObjetivo());

        meta.setNomeMeta(detalhes.getNomeMeta());
        meta.setValorObjetivo(detalhes.getValorObjetivo());
        meta.setValorAtual(atual);
        meta.setDataLimite(detalhes.getDataLimite());
        meta.setCategoria(detalhes.getCategoria());
        espacos.validarEspacoOpcional(UsuarioAtual.uid(), detalhes.getEspacoId());
        meta.setEspacoId(detalhes.getEspacoId());
        return metaFinanceiraRepository.save(meta);
    }

    @Transactional
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteMeta(@PathVariable Long id) {
        MetaFinanceira meta = buscar(id);
        List<Saida> aportes = saidaRepository.findByMetaIdOrderByDataDesc(id);
        aportes.forEach(s -> {
            s.setMetaId(null);
            s.setTipo("variável");
            s.setCategoria("outros");
        });
        saidaRepository.saveAll(aportes);

        metaFinanceiraRepository.delete(meta);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/aportes")
    public List<Saida> listarAportes(@PathVariable Long id) {
        buscar(id);
        return saidaRepository.findByMetaIdOrderByDataDesc(id);
    }

    @Transactional
    @PostMapping("/{id}/aportes")
    public ResponseEntity<?> criarAporte(@PathVariable Long id, @Valid @RequestBody AporteRequest req) {
        String userId = UsuarioAtual.uid();
        MetaFinanceira meta = buscar(id);

        BigDecimal atual = meta.getValorAtual() != null ? meta.getValorAtual() : BigDecimal.ZERO;
        BigDecimal restante = meta.getValorObjetivo().subtract(atual);

        if (restante.compareTo(BigDecimal.ZERO) <= 0) {
            return ResponseEntity.badRequest()
                    .body(Map.of("erro", "Esta meta já foi alcançada.", "status", 400));
        }
        if (req.valor().compareTo(restante) > 0) {
            String falta = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(restante);
            return ResponseEntity.badRequest().body(Map.of(
                    "erro", "O aporte não pode ser maior que o valor que falta para a meta (" + falta + ").",
                    "status", 400));
        }

        String obs = req.descricao() != null ? req.descricao().trim() : "";
        if (obs.length() > 80) obs = obs.substring(0, 80);

        Saida saida = new Saida();
        saida.setDescricao("Aporte: " + meta.getNomeMeta() + (obs.isEmpty() ? "" : " - " + obs));
        saida.setValor(req.valor());
        saida.setData(req.data() != null ? req.data() : LocalDate.now(clock));
        saida.setTipo("aporte");
        saida.setCategoria("metas");
        saida.setUserId(userId);
        saida.setMetaId(id);
        saida.setEspacoId(meta.getEspacoId()); // aporte herda o escopo da meta
        saidaRepository.save(saida);

        meta.setValorAtual(atual.add(req.valor()));
        return ResponseEntity.ok(metaFinanceiraRepository.save(meta));
    }

    @Transactional
    @DeleteMapping("/{id}/aportes/{saidaId}")
    public MetaFinanceira removerAporte(@PathVariable Long id, @PathVariable Long saidaId) {
        MetaFinanceira meta = buscar(id);

        Saida saida = saidaRepository.findById(saidaId)
                .filter(s -> id.equals(s.getMetaId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Aporte não encontrado."));

        BigDecimal atual = meta.getValorAtual() != null ? meta.getValorAtual() : BigDecimal.ZERO;
        BigDecimal novo = atual.subtract(saida.getValor());
        meta.setValorAtual(novo.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : novo);

        saidaRepository.delete(saida);
        return metaFinanceiraRepository.save(meta);
    }

    private MetaFinanceira buscar(Long id) {
        String userId = UsuarioAtual.uid();
        return metaFinanceiraRepository.findById(id)
                .filter(m -> espacos.podeAcessar(userId, m.getUserId(), m.getEspacoId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meta não encontrada."));
    }

    private void validarProgresso(BigDecimal atual, BigDecimal objetivo) {
        if (atual.compareTo(objetivo) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "O valor economizado não pode ser maior que o objetivo.");
        }
    }
}