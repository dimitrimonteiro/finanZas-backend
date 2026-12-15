package com.finanzas.finanzas.service;

import com.finanzas.finanzas.dto.DesfazerUltimoResponse;
import com.finanzas.finanzas.model.Entrada;
import com.finanzas.finanzas.model.Saida;
import com.finanzas.finanzas.repository.EntradaRepository;
import com.finanzas.finanzas.repository.SaidaRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Undo: deletes the current user's most recently created transaction,
 * whichever side (entrada/saida) it is on.
 *
 * <p>This is the only delete the WhatsApp bot may perform, and it is
 * deliberately narrow: the caller cannot choose <em>which</em> record goes
 * away — always the latest one, always the caller's own — so a leaked bot
 * key cannot wipe arbitrary history the way {@code DELETE /api/saidas/{id}}
 * would. "Most recent" means creation time ({@code criadoEm}), not the
 * user-chosen transaction date, so undoing a backdated entry ("gastei 45
 * uber ontem") removes that entry, not whatever has the newest date.
 * Records created before {@code criadoEm} existed have it {@code null} and
 * count as the oldest; among themselves they fall back to date, then id.
 *
 * <p>Goal contributions ({@code tipo=aporte}) are never removed here: if
 * the latest transaction is one, the undo is refused with 409 instead of
 * silently deleting an older, unrelated transaction. Contributions are
 * managed from the Metas screen, which also keeps the goal balance in sync.
 */
@Service
public class DesfazerUltimoLancamentoService {

    /** Latest first; legacy rows (null criadoEm) last — Postgres sorts DESC nulls first by default. */
    private static final Sort MAIS_RECENTE = Sort.by(
            Sort.Order.desc("criadoEm").nullsLast(),
            Sort.Order.desc("data"),
            Sort.Order.desc("id"));

    private final EntradaRepository entradaRepository;
    private final SaidaRepository saidaRepository;

    public DesfazerUltimoLancamentoService(EntradaRepository entradaRepository,
                                           SaidaRepository saidaRepository) {
        this.entradaRepository = entradaRepository;
        this.saidaRepository = saidaRepository;
    }

    @Transactional
    public DesfazerUltimoResponse desfazerUltimo(String userId) {
        Entrada entrada = primeira(entradaRepository.findByUserId(userId, PageRequest.of(0, 1, MAIS_RECENTE)));
        Saida saida = primeira(saidaRepository.findByUserId(userId, PageRequest.of(0, 1, MAIS_RECENTE)));

        if (entrada == null && saida == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Nenhum lançamento para desfazer.");
        }
        if (entradaEhMaisRecente(entrada, saida)) {
            entradaRepository.delete(entrada);
            return new DesfazerUltimoResponse(entrada.getId(), TipoLancamento.ENTRADA.valorApi(),
                    entrada.getDescricao(), entrada.getValor(), entrada.getCategoria(), entrada.getData());
        }
        if (ehAporte(saida)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "O último lançamento é um aporte de meta e só pode ser removido pela tela de Metas.");
        }
        saidaRepository.delete(saida);
        return new DesfazerUltimoResponse(saida.getId(), TipoLancamento.SAIDA.valorApi(),
                saida.getDescricao(), saida.getValor(), saida.getCategoria(), saida.getData());
    }

    private static <T> T primeira(List<T> lista) {
        return lista.isEmpty() ? null : lista.get(0);
    }

    private static boolean ehAporte(Saida saida) {
        return "aporte".equals(saida.getTipo()) || saida.getMetaId() != null;
    }

    /**
     * Pure comparison of the latest entrada vs. the latest saida (either may
     * be {@code null}): newer {@code criadoEm} wins, {@code null} counts as
     * oldest, ties fall back to transaction date and then id. The id
     * tie-break only orders deterministically — ids are not comparable
     * across tables, but an exact criadoEm+data tie across sides is
     * vanishingly rare and either record is "the last one" to the user.
     */
    static boolean entradaEhMaisRecente(Entrada entrada, Saida saida) {
        if (entrada == null) {
            return false;
        }
        if (saida == null) {
            return true;
        }
        int porCriacao = criadoEmOuMinimo(entrada.getCriadoEm())
                .compareTo(criadoEmOuMinimo(saida.getCriadoEm()));
        if (porCriacao != 0) {
            return porCriacao > 0;
        }
        int porData = entrada.getData().compareTo(saida.getData());
        if (porData != 0) {
            return porData > 0;
        }
        return entrada.getId() > saida.getId();
    }

    private static LocalDateTime criadoEmOuMinimo(LocalDateTime criadoEm) {
        return criadoEm != null ? criadoEm : LocalDateTime.MIN;
    }
}
