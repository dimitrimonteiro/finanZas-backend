package com.finanzas.finanzas.model;

/**
 * Stored lifecycle of a space invite. Expiry is not stored: a
 * {@code PENDENTE} invite past {@code expiraEm} is reported to clients as
 * {@code EXPIRADO} and can no longer be accepted.
 */
public enum StatusConvite {
    PENDENTE,
    ACEITO,
    REVOGADO
}
