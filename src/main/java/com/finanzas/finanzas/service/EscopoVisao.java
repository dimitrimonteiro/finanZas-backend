package com.finanzas.finanzas.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

/**
 * Which records a list/total/insights call should see:
 * <ul>
 *   <li>{@code pessoal} — only the caller's own records with no space;</li>
 *   <li>{@code compartilhado} — only records of spaces the caller belongs
 *       to (optionally narrowed to one {@code espacoId});</li>
 *   <li>{@code tudo} (default) — personal plus every shared space, merged.
 *       For a user with no space this is exactly the old behaviour, so
 *       existing clients keep working unchanged.</li>
 * </ul>
 * {@link #idsParaConsulta} resolves the space ids a repository query must
 * match; the sentinel {@code -1} keeps {@code IN :ids} valid (and empty)
 * when the caller belongs to no space.
 */
public enum EscopoVisao {
    PESSOAL,
    COMPARTILHADO,
    TUDO;

    public static final List<Long> NENHUM = List.of(-1L);

    public static EscopoVisao parse(String escopo) {
        if (escopo == null || escopo.isBlank()) return TUDO;
        return switch (escopo.trim().toLowerCase(Locale.ROOT)) {
            case "pessoal" -> PESSOAL;
            case "compartilhado" -> COMPARTILHADO;
            case "tudo" -> TUDO;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Parâmetro escopo inválido; use pessoal, compartilhado ou tudo.");
        };
    }

    /**
     * @param idsDoUsuario   spaces the caller belongs to
     * @param espacoIdFiltro optional single-space filter (already validated
     *                       as a space the caller belongs to); implies the
     *                       shared records of that space only
     */
    public List<Long> idsParaConsulta(List<Long> idsDoUsuario, Long espacoIdFiltro) {
        if (this == PESSOAL) return NENHUM;
        if (espacoIdFiltro != null) return List.of(espacoIdFiltro);
        return idsDoUsuario.isEmpty() ? NENHUM : idsDoUsuario;
    }

    /** Whether personal (space-less) records of the caller are included. */
    public boolean incluiPessoal(Long espacoIdFiltro) {
        return this != COMPARTILHADO && espacoIdFiltro == null;
    }
}
