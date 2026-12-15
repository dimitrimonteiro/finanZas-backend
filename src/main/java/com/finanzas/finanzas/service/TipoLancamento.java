package com.finanzas.finanzas.service;

/** Whether a transaction adds money ({@code entrada}) or removes it ({@code saida}). */
public enum TipoLancamento {
    ENTRADA("entrada"),
    SAIDA("saida");

    private final String valorApi;

    TipoLancamento(String valorApi) {
        this.valorApi = valorApi;
    }

    /** Lowercase value used in JSON/CSV payloads, matching the existing API vocabulary. */
    public String valorApi() {
        return valorApi;
    }
}
