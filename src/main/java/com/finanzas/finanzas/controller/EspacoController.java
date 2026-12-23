package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.dto.AceitarConviteRequest;
import com.finanzas.finanzas.dto.ConviteEspacoResponse;
import com.finanzas.finanzas.dto.CriarConviteRequest;
import com.finanzas.finanzas.dto.CriarEspacoRequest;
import com.finanzas.finanzas.dto.EspacoResponse;
import com.finanzas.finanzas.dto.MembroEspacoResponse;
import com.finanzas.finanzas.security.UsuarioAtual;
import com.finanzas.finanzas.service.AssinaturaService;
import com.finanzas.finanzas.service.EspacoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Shared spaces: {@code /api/espacos}. Web JWT only in practice — the
 * WhatsApp bot allowlist ({@code BotRoutePolicy}) does not include these
 * routes, so a leaked bot key cannot manage membership.
 */
@RestController
@RequestMapping("/api/espacos")
public class EspacoController {

    private final EspacoService espacos;
    private final AssinaturaService assinaturas;

    public EspacoController(EspacoService espacos, AssinaturaService assinaturas) {
        this.espacos = espacos;
        this.assinaturas = assinaturas;
    }

    private void exigirProCasal() {
        assinaturas.exigirPro(UsuarioAtual.uid(), UsuarioAtual.email(), "Finanças do casal");
    }

    @GetMapping
    public List<EspacoResponse> listar() {
        return espacos.listar(UsuarioAtual.uid());
    }

    @PostMapping
    public ResponseEntity<EspacoResponse> criar(@Valid @RequestBody CriarEspacoRequest req) {
        exigirProCasal();
        EspacoResponse criado = espacos.criar(
                UsuarioAtual.uid(), UsuarioAtual.email(), UsuarioAtual.nome(), req.nome());
        return ResponseEntity.status(HttpStatus.CREATED).body(criado);
    }

    @GetMapping("/{id}")
    public EspacoResponse detalhe(@PathVariable Long id) {
        return espacos.detalhe(UsuarioAtual.uid(), id);
    }

    @PutMapping("/{id}")
    public EspacoResponse renomear(@PathVariable Long id, @Valid @RequestBody CriarEspacoRequest req) {
        return espacos.renomear(UsuarioAtual.uid(), id, req.nome());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        espacos.excluir(UsuarioAtual.uid(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/membros")
    public List<MembroEspacoResponse> membros(@PathVariable Long id) {
        return espacos.membros(UsuarioAtual.uid(), id);
    }

    @DeleteMapping("/{id}/membros/{userId}")
    public ResponseEntity<Void> removerMembro(@PathVariable Long id, @PathVariable String userId) {
        espacos.removerMembro(UsuarioAtual.uid(), id, userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/sair")
    public ResponseEntity<Void> sair(@PathVariable Long id) {
        espacos.sair(UsuarioAtual.uid(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/convites")
    public ResponseEntity<ConviteEspacoResponse> criarConvite(
            @PathVariable Long id, @Valid @RequestBody(required = false) CriarConviteRequest req) {
        exigirProCasal();
        ConviteEspacoResponse convite = espacos.criarConvite(
                UsuarioAtual.uid(), id, req != null ? req.email() : null);
        return ResponseEntity.status(HttpStatus.CREATED).body(convite);
    }

    @GetMapping("/{id}/convites")
    public List<ConviteEspacoResponse> listarConvites(@PathVariable Long id) {
        return espacos.listarConvites(UsuarioAtual.uid(), id);
    }

    @DeleteMapping("/{id}/convites/{conviteId}")
    public ResponseEntity<Void> revogarConvite(@PathVariable Long id, @PathVariable Long conviteId) {
        espacos.revogarConvite(UsuarioAtual.uid(), id, conviteId);
        return ResponseEntity.noContent().build();
    }

    /** Invites addressed to the caller's e-mail, still pending (codes not included). */
    @GetMapping("/convites/pendentes")
    public List<ConviteEspacoResponse> convitesPendentes() {
        UsuarioAtual.uid();
        return espacos.convitesPendentesPara(UsuarioAtual.email());
    }

    @PostMapping("/convites/aceitar")
    public EspacoResponse aceitar(@Valid @RequestBody AceitarConviteRequest req) {
        exigirProCasal();
        return espacos.aceitar(
                UsuarioAtual.uid(), UsuarioAtual.email(), UsuarioAtual.nome(), req.codigo(), req.conviteId());
    }
}
