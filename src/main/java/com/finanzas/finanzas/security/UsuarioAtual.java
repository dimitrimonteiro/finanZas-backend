package com.finanzas.finanzas.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

public final class UsuarioAtual {

    private UsuarioAtual() {}

    public static String uid() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Não autenticado.");
        }
        if (tem(auth, "ROLE_BOT")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acesso negado.");
        }
        return auth.getName();
    }

    /** JWT {@code email} claim, or {@code null} (bot auth / tokens without it). */
    public static String email() {
        return claim("email");
    }

    /** Firebase {@code auth_time} (epoch seconds): when the user last signed in / reauthenticated. */
    public static Long authTime() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) return null;
        Object v = jwt.getClaim("auth_time");
        return v instanceof Number n ? n.longValue() : null;
    }

    /** JWT {@code name} claim, or {@code null}. Display only. */
    public static String nome() {
        return claim("name");
    }

    private static String claim(String nome) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) return null;
        String valor = jwt.getClaimAsString(nome);
        return valor != null && !valor.isBlank() ? valor : null;
    }

    public static boolean ehBot() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && (tem(auth, "ROLE_BOT") || tem(auth, "ROLE_BOT_USER"));
    }

    public static boolean ehBotSemUsuario() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && tem(auth, "ROLE_BOT");
    }

    private static boolean tem(Authentication auth, String role) {
        return auth.getAuthorities().stream().anyMatch(a -> role.equals(a.getAuthority()));
    }
}