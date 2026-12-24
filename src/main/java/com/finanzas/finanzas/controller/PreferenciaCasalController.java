package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.dto.CasalPreferenciaRequest;
import com.finanzas.finanzas.model.PreferenciaDashboard;
import com.finanzas.finanzas.repository.PreferenciaDashboardRepository;
import com.finanzas.finanzas.security.UsuarioAtual;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Liga/desliga a conta casal na interface. Quem usa sozinho desliga e some
 * tudo que é compartilhado (seletor de escopo, "compartilhar com o casal",
 * seção em Configurações); os dados e espaços existentes não são apagados.
 * Sem gate Pro: esconder o recurso não pode exigir assinatura.
 */
@RestController
@RequestMapping("/api/preferencias/casal")
public class PreferenciaCasalController {
    private final PreferenciaDashboardRepository repository;

    public PreferenciaCasalController(PreferenciaDashboardRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public Map<String, Boolean> get() {
        boolean ativo = repository.findByUserId(UsuarioAtual.uid())
                .map(PreferenciaDashboard::isCasalAtivo)
                .orElse(true);
        return Map.of("ativo", ativo);
    }

    @PutMapping
    public Map<String, Boolean> put(@Valid @RequestBody CasalPreferenciaRequest request) {
        PreferenciaDashboard preferencia = repository.findByUserId(UsuarioAtual.uid())
                .orElseGet(PreferenciaDashboard::new);
        preferencia.setUserId(UsuarioAtual.uid());
        if (preferencia.getLayoutJson() == null) {
            preferencia.setLayoutJson("");
        }
        preferencia.setCasalAtivo(request.ativo());
        repository.save(preferencia);
        return Map.of("ativo", preferencia.isCasalAtivo());
    }
}
