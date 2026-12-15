package com.finanzas.finanzas.service;

/**
 * The free text could not be interpreted as a transaction. The message is
 * written for the end user (pt-BR) and is safe to return in a 400 response.
 */
public class LancamentoInvalidoException extends IllegalArgumentException {

    public LancamentoInvalidoException(String mensagem) {
        super(mensagem);
    }
}
