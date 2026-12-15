package com.finanzas.finanzas.dto;

import com.fasterxml.jackson.annotation.JsonAlias;

/**
 * Quick-add request: free text plus explicit confirmation.
 *
 * @param text    phrase to interpret, e.g. "gastei 50 no mercado"
 *                ({@code texto} accepted as alias)
 * @param confirm false/null returns a draft only; true persists it
 *                ({@code confirmar} accepted as alias)
 */
public record LancamentoRapidoRequest(
        @JsonAlias("texto") String text,
        @JsonAlias("confirmar") Boolean confirm) {

    public boolean confirmado() {
        return Boolean.TRUE.equals(confirm);
    }
}
