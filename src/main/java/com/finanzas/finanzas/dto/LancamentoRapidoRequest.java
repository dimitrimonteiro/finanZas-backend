package com.finanzas.finanzas.dto;

import com.fasterxml.jackson.annotation.JsonAlias;

/**
 * Quick-add request: free text plus explicit confirmation.
 *
 * @param text     phrase to interpret, e.g. "gastei 50 no mercado"
 *                 ({@code texto} accepted as alias)
 * @param confirm  false/null returns a draft only; true persists it
 *                 ({@code confirmar} accepted as alias)
 * @param espacoId optional shared space the persisted record belongs to;
 *                 null = personal. Validated even for drafts so the UI
 *                 fails before the user confirms.
 */
public record LancamentoRapidoRequest(
        @JsonAlias("texto") String text,
        @JsonAlias("confirmar") Boolean confirm,
        Long espacoId) {

    public LancamentoRapidoRequest(String text, Boolean confirm) {
        this(text, confirm, null);
    }

    public boolean confirmado() {
        return Boolean.TRUE.equals(confirm);
    }
}
