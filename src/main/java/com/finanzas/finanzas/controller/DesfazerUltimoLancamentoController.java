package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.dto.DesfazerUltimoResponse;
import com.finanzas.finanzas.security.UsuarioAtual;
import com.finanzas.finanzas.service.DesfazerUltimoLancamentoService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Undo last transaction: {@code POST /api/lancamentos/desfazer-ultimo}.
 *
 * <p>Exists for the WhatsApp bot's {@code desfazer} command: the bot route
 * allowlist blocks {@code DELETE /api/entradas|saidas/{id}} (arbitrary
 * deletes), so undo gets this dedicated, ownership-scoped endpoint that can
 * only ever remove the caller's own most recent transaction and returns
 * what was removed. Web (Firebase JWT) callers may use it too. Returns 404
 * when there is nothing to undo and 409 when the latest transaction is a
 * goal contribution. See {@link DesfazerUltimoLancamentoService}.
 */
@RestController
@RequestMapping("/api/lancamentos")
@Tag(name = "Lancamento rapido", description = "Desfaz o ultimo lancamento confirmado")
public class DesfazerUltimoLancamentoController {

    private final DesfazerUltimoLancamentoService service;

    public DesfazerUltimoLancamentoController(DesfazerUltimoLancamentoService service) {
        this.service = service;
    }

    @PostMapping("/desfazer-ultimo")
    public DesfazerUltimoResponse desfazerUltimo() {
        return service.desfazerUltimo(UsuarioAtual.uid());
    }
}
