package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.dto.ExcluirContaRequest;
import com.finanzas.finanzas.security.UsuarioAtual;
import com.finanzas.finanzas.service.ContaService;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/conta")
public class ContaController {

    private final ContaService contaService;

    public ContaController(ContaService contaService) {
        this.contaService = contaService;
    }

    /** LGPD: erases the account data; client then deletes the Firebase user. */
    @DeleteMapping
    public Map<String, Object> excluir(@RequestBody ExcluirContaRequest request) {
        contaService.excluir(UsuarioAtual.uid(), UsuarioAtual.email(),
                request == null ? null : request.confirmacao(), UsuarioAtual.authTime());
        return Map.of("excluida", true);
    }
}
