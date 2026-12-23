package com.finanzas.finanzas.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finanzas.finanzas.dto.DashboardLayoutRequest;
import com.finanzas.finanzas.model.PreferenciaDashboard;
import com.finanzas.finanzas.repository.PreferenciaDashboardRepository;
import com.finanzas.finanzas.security.UsuarioAtual;
import com.finanzas.finanzas.service.AssinaturaService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/preferencias/dashboard")
public class PreferenciaDashboardController {
    private final PreferenciaDashboardRepository repository;
    private final ObjectMapper objectMapper;
    private final AssinaturaService assinaturas;

    public PreferenciaDashboardController(PreferenciaDashboardRepository repository, ObjectMapper objectMapper,
                                          AssinaturaService assinaturas) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.assinaturas = assinaturas;
    }

    @GetMapping
    public Map<String, String> get() {
        return repository.findByUserId(UsuarioAtual.uid())
                .map(p -> Map.of("layoutJson", p.getLayoutJson()))
                .orElseGet(() -> Map.of("layoutJson", ""));
    }

    @PutMapping
    public Map<String, String> put(@Valid @RequestBody DashboardLayoutRequest request) {
        assinaturas.exigirPro(UsuarioAtual.uid(), UsuarioAtual.email(), "Dashboard customizável");
        validarJson(request.layoutJson());
        PreferenciaDashboard preferencia = repository.findByUserId(UsuarioAtual.uid())
                .orElseGet(PreferenciaDashboard::new);
        preferencia.setUserId(UsuarioAtual.uid());
        preferencia.setLayoutJson(request.layoutJson());
        repository.save(preferencia);
        return Map.of("layoutJson", preferencia.getLayoutJson());
    }

    private void validarJson(String layoutJson) {
        try {
            if (!objectMapper.readTree(layoutJson).isArray()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Layout inválido.");
            }
        } catch (JsonProcessingException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Layout inválido.");
        }
    }
}
