package com.finanzas.finanzas.service;

/**
 * Turns a short free-text phrase ("gastei 50 no mercado") into a draft
 * transaction.
 *
 * <p>Deliberately an interface: today the implementation is rule-based
 * ({@link InterpretadorLancamentoPorRegras}, no external calls, deterministic
 * and unit-testable); an LLM-backed implementation can replace it later
 * without touching the controller or the API contract.
 */
public interface InterpretadorLancamento {

    /**
     * @throws LancamentoInvalidoException if the text has no usable amount,
     *                                     is ambiguous, or is otherwise not
     *                                     interpretable; the message explains
     *                                     what to fix
     */
    LancamentoInterpretado interpretar(String texto);
}
