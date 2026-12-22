package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.model.Saida;
import com.finanzas.finanzas.repository.SaidaRepository;
import com.finanzas.finanzas.security.UsuarioAtual;
import com.finanzas.finanzas.service.EspacoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Expenses; same shared-space and {@code escopo} semantics as
 * {@link EntradaController}. Goal contributions ({@code metaId}) stay
 * read-only here whoever made them.
 */
@RestController
@RequestMapping("/api/saidas")
public class SaidaController {

    private final SaidaRepository saidaRepository;
    private final EspacoService espacos;

    public SaidaController(SaidaRepository saidaRepository, EspacoService espacos) {
        this.saidaRepository = saidaRepository;
        this.espacos = espacos;
    }

    @GetMapping
    public List<Saida> getAllSaidas(@RequestParam(required = false) String escopo,
                                    @RequestParam(required = false) Long espacoId) {
        String userId = UsuarioAtual.uid();
        EspacoService.Consulta consulta = espacos.resolverConsulta(userId, escopo, espacoId);
        return saidaRepository.findNoEscopo(userId, consulta.incluiPessoal(), consulta.espacoIds());
    }

    @GetMapping("/total")
    public Map<String, BigDecimal> getTotalSaidas(@RequestParam(required = false) String escopo,
                                                  @RequestParam(required = false) Long espacoId) {
        String userId = UsuarioAtual.uid();
        EspacoService.Consulta consulta = espacos.resolverConsulta(userId, escopo, espacoId);
        return Map.of("total",
                saidaRepository.sumNoEscopo(userId, consulta.incluiPessoal(), consulta.espacoIds()));
    }

    @GetMapping("/{id}")
    public Saida getSaidaById(@PathVariable Long id) {
        return buscar(id);
    }

    @PostMapping
    public Saida createSaida(@Valid @RequestBody Saida saida) {
        String userId = UsuarioAtual.uid();
        rejeitarValoresReservados(saida);
        espacos.validarEspacoOpcional(userId, saida.getEspacoId());
        saida.setId(null); // impede sobrescrever um registro existente enviando um id
        saida.setUserId(userId);
        saida.setRecorrenteId(null); // só o sistema define
        saida.setMetaId(null);       // só o sistema define (aportes)
        if (saida.getTipo() == null) saida.setTipo("variável");
        if (saida.getCategoria() == null) saida.setCategoria("outros");
        return saidaRepository.save(saida);
    }

    @PutMapping("/{id}")
    public Saida updateSaida(@PathVariable Long id, @Valid @RequestBody Saida detalhes) {
        String userId = UsuarioAtual.uid();
        Saida saida = buscar(id);
        if (saida.getMetaId() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Aportes de metas só podem ser alterados pela tela de Metas.");
        }
        rejeitarValoresReservados(detalhes);
        espacos.validarEspacoOpcional(userId, detalhes.getEspacoId());

        saida.setDescricao(detalhes.getDescricao());
        saida.setValor(detalhes.getValor());
        saida.setData(detalhes.getData());
        saida.setTipo(detalhes.getTipo() != null ? detalhes.getTipo() : "variável");
        saida.setCategoria(detalhes.getCategoria() != null ? detalhes.getCategoria() : "outros");
        saida.setEspacoId(detalhes.getEspacoId());
        return saidaRepository.save(saida);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteSaida(@PathVariable Long id) {
        Saida saida = buscar(id);
        if (saida.getMetaId() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Aportes de metas só podem ser removidos pela tela de Metas.");
        }
        saidaRepository.delete(saida);
        return ResponseEntity.noContent().build();
    }

    private Saida buscar(Long id) {
        String userId = UsuarioAtual.uid();
        return saidaRepository.findById(id)
                .filter(s -> espacos.podeAcessar(userId, s.getUserId(), s.getEspacoId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Saída não encontrada."));
    }

    private void rejeitarValoresReservados(Saida s) {
        if ("aporte".equals(s.getTipo()) || "metas".equals(s.getCategoria())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Valor reservado para o sistema.");
        }
    }
}
