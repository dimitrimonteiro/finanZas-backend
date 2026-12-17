package com.finanzas.finanzas.controller;

import com.finanzas.finanzas.dto.LancamentoRapidoRequest;
import com.finanzas.finanzas.dto.LancamentoRapidoResponse;
import com.finanzas.finanzas.model.Entrada;
import com.finanzas.finanzas.model.Saida;
import com.finanzas.finanzas.repository.EntradaRepository;
import com.finanzas.finanzas.repository.SaidaRepository;
import com.finanzas.finanzas.security.UsuarioAtual;
import com.finanzas.finanzas.service.InterpretadorLancamento;
import com.finanzas.finanzas.service.LancamentoInterpretado;
import com.finanzas.finanzas.service.LancamentoInvalidoException;
import com.finanzas.finanzas.service.TipoLancamento;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Natural-language quick add: {@code POST /api/lancamentos/rapido}.
 *
 * <p>Two-step by design, mirroring chat assistants: with
 * {@code confirm=false} (default) the phrase is only interpreted and the
 * draft returned for the user to check; with {@code confirm=true} the
 * interpreted transaction is persisted for the current user (web JWT or
 * linked WhatsApp bot). Uninterpretable text returns 400 with a pt-BR
 * explanation in the standard {@code {"erro": ...}} body.
 */
@RestController
@RequestMapping("/api/lancamentos")
@Tag(name = "Lancamento rapido", description = "Interpretacao de texto livre em lancamento (rascunho e confirmacao)")
public class LancamentoRapidoController {

    private final InterpretadorLancamento interpretador;
    private final EntradaRepository entradaRepository;
    private final SaidaRepository saidaRepository;

    public LancamentoRapidoController(InterpretadorLancamento interpretador,
                                      EntradaRepository entradaRepository,
                                      SaidaRepository saidaRepository) {
        this.interpretador = interpretador;
        this.entradaRepository = entradaRepository;
        this.saidaRepository = saidaRepository;
    }

    @PostMapping("/rapido")
    public LancamentoRapidoResponse rapido(@RequestBody LancamentoRapidoRequest request) {
        String userId = UsuarioAtual.uid();
        LancamentoInterpretado lancamento = interpretar(request);

        if (!request.confirmado()) {
            return resposta(false, null, lancamento);
        }
        Long id = lancamento.tipo() == TipoLancamento.ENTRADA
                ? salvarEntrada(lancamento, userId)
                : salvarSaida(lancamento, userId);
        return resposta(true, id, lancamento);
    }

    private LancamentoInterpretado interpretar(LancamentoRapidoRequest request) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe o texto do lançamento.");
        }
        try {
            return interpretador.interpretar(request.text());
        } catch (LancamentoInvalidoException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    private Long salvarEntrada(LancamentoInterpretado lancamento, String userId) {
        Entrada entrada = new Entrada();
        entrada.setDescricao(lancamento.descricao());
        entrada.setValor(lancamento.valor());
        entrada.setData(lancamento.data());
        entrada.setCategoria(lancamento.categoria());
        entrada.setSalario("salario".equals(lancamento.categoria()));
        entrada.setUserId(userId);
        return entradaRepository.save(entrada).getId();
    }

    private Long salvarSaida(LancamentoInterpretado lancamento, String userId) {
        Saida saida = new Saida();
        saida.setDescricao(lancamento.descricao());
        saida.setValor(lancamento.valor());
        saida.setData(lancamento.data());
        saida.setCategoria(lancamento.categoria());
        saida.setTipo("variável");
        saida.setUserId(userId);
        return saidaRepository.save(saida).getId();
    }

    private LancamentoRapidoResponse resposta(boolean confirmado, Long id, LancamentoInterpretado l) {
        return new LancamentoRapidoResponse(
                confirmado, id, l.tipo().valorApi(), l.valor(), l.categoria(), l.descricao(), l.data());
    }
}
