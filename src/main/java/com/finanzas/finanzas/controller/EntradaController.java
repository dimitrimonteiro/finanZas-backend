package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.model.Entrada;
import com.finanzas.finanzas.repository.EntradaRepository;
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
 * Income entries. A record with {@code espacoId} belongs to a shared space
 * and is visible/editable by all its members; without it, it is personal.
 * List/total accept {@code ?escopo=pessoal|compartilhado|tudo} (default
 * {@code tudo}: personal + shared, which for users without a space is the
 * old behaviour) and {@code ?espacoId=} to narrow to one space.
 */
@RestController
@RequestMapping("/api/entradas")
public class EntradaController {

    private final EntradaRepository entradaRepository;
    private final EspacoService espacos;

    public EntradaController(EntradaRepository entradaRepository, EspacoService espacos) {
        this.entradaRepository = entradaRepository;
        this.espacos = espacos;
    }

    @GetMapping
    public List<Entrada> getAllEntradas(@RequestParam(required = false) String escopo,
                                        @RequestParam(required = false) Long espacoId) {
        String userId = UsuarioAtual.uid();
        EspacoService.Consulta consulta = espacos.resolverConsulta(userId, escopo, espacoId);
        return entradaRepository.findNoEscopo(userId, consulta.incluiPessoal(), consulta.espacoIds());
    }

    @GetMapping("/total")
    public Map<String, BigDecimal> getTotalEntradas(@RequestParam(required = false) String escopo,
                                                    @RequestParam(required = false) Long espacoId) {
        String userId = UsuarioAtual.uid();
        EspacoService.Consulta consulta = espacos.resolverConsulta(userId, escopo, espacoId);
        return Map.of("total",
                entradaRepository.sumNoEscopo(userId, consulta.incluiPessoal(), consulta.espacoIds()));
    }

    @GetMapping("/{id}")
    public Entrada getEntradaById(@PathVariable Long id) {
        return buscar(id);
    }

    @PostMapping
    public Entrada createEntrada(@Valid @RequestBody Entrada entrada) {
        String userId = UsuarioAtual.uid();
        espacos.validarEspacoOpcional(userId, entrada.getEspacoId());
        entrada.setId(null); // impede sobrescrever um registro existente enviando um id
        entrada.setUserId(userId);
        entrada.setRecorrenteId(null); // só o sistema define
        if (entrada.getCategoria() == null) entrada.setCategoria("outros");
        entrada.setSalario("salario".equals(entrada.getCategoria()));
        return entradaRepository.save(entrada);
    }

    @PutMapping("/{id}")
    public Entrada updateEntrada(@PathVariable Long id, @Valid @RequestBody Entrada detalhes) {
        String userId = UsuarioAtual.uid();
        Entrada entrada = buscar(id);
        // espacoId in the body moves the record personal <-> shared (or
        // between spaces); the caller must belong to the target space.
        espacos.validarEspacoOpcional(userId, detalhes.getEspacoId());
        entrada.setDescricao(detalhes.getDescricao());
        entrada.setValor(detalhes.getValor());
        entrada.setData(detalhes.getData());
        entrada.setCategoria(detalhes.getCategoria() != null ? detalhes.getCategoria() : "outros");
        entrada.setSalario("salario".equals(entrada.getCategoria()));
        entrada.setEspacoId(detalhes.getEspacoId());
        return entradaRepository.save(entrada);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteEntrada(@PathVariable Long id) {
        entradaRepository.delete(buscar(id));
        return ResponseEntity.noContent().build();
    }

    private Entrada buscar(Long id) {
        String userId = UsuarioAtual.uid();
        return entradaRepository.findById(id)
                .filter(e -> espacos.podeAcessar(userId, e.getUserId(), e.getEspacoId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Entrada não encontrada."));
    }
}
