package com.finanzas.finanzas.service;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rule-based pt-BR interpreter for quick-add phrases such as
 * "gastei 50 no mercado", "paguei R$ 1.200 de aluguel ontem" or
 * "recebi 3.000 de salário".
 *
 * <p>No external AI/API calls: amount, type, category, description and date
 * are derived from the patterns below, so behaviour is deterministic and
 * fully unit-tested. Categories are restricted to the closed sets already
 * accepted by the {@code Entrada} and {@code Saida} entities.
 *
 * <p>Ambiguity is rejected instead of guessed when money is at stake
 * (two amounts, both an income and an expense verb); a phrase with no verb
 * at all ("mercado 50") defaults to an expense, and the caller always gets
 * a draft to confirm before anything is persisted.
 */
@Service
public class InterpretadorLancamentoPorRegras implements InterpretadorLancamento {

    static final int TEXTO_MAX = 280;
    private static final BigDecimal VALOR_MAX = new BigDecimal("999999999.99");

    /**
     * Amounts in pt-BR formats: 50 · 50,90 · 50.90 · 1.200 · 1.200,50,
     * optionally prefixed with R$ and/or suffixed with mil/k/reais.
     * Lookarounds keep a longer number from being partially matched.
     */
    private static final Pattern VALOR = Pattern.compile(
            "(?<![\\da-z]|[.,]\\d)(r\\$\\s*)?"
                    + "(\\d{1,3}(?:\\.\\d{3})+(?:,\\d{1,2})?|\\d+,\\d{1,2}|\\d+\\.\\d{1,2}|\\d+)"
                    + "(\\s*(?:mil|k|reais|real)\\b)?"
                    + "(?![\\da-z]|[.,]\\d)");

    private static final Pattern DATA_EXPLICITA =
            Pattern.compile("(?<!\\d)(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?(?!\\d)");

    private static final Set<String> VERBOS_SAIDA =
            Set.of("gastei", "paguei", "comprei", "gasto", "despesa", "saiu", "debitou");
    private static final Set<String> VERBOS_ENTRADA =
            Set.of("recebi", "ganhei", "entrou", "depositou", "creditou");
    /** Nouns that imply income when no verb says otherwise. */
    private static final Set<String> DICAS_ENTRADA = Set.of("salario", "holerite", "contracheque");
    private static final Map<String, Integer> DICAS_DATA =
            Map.of("hoje", 0, "ontem", -1, "anteontem", -2);
    /** Filler words trimmed from the edges of the description only. */
    private static final Set<String> PREPOSICOES = Set.of(
            "de", "do", "da", "dos", "das", "no", "na", "nos", "nas", "em",
            "por", "com", "para", "pra", "ao", "a", "o", "um", "uma", "meu", "minha");

    /** Keyword → expense category (closed set of {@code Saida}, minus reserved "metas"). */
    private static final Map<String, List<String>> CATEGORIAS_SAIDA = new LinkedHashMap<>();
    /** Keyword → income category (closed set of {@code Entrada}). */
    private static final Map<String, List<String>> CATEGORIAS_ENTRADA = new LinkedHashMap<>();

    static {
        CATEGORIAS_SAIDA.put("assinaturas", List.of(
                "assinatura", "assinaturas", "netflix", "spotify", "amazon prime", "disney",
                "hbo", "youtube premium", "icloud", "chatgpt", "deezer", "globoplay"));
        CATEGORIAS_SAIDA.put("moradia", List.of(
                "moradia", "aluguel", "condominio", "conta de luz", "luz", "energia",
                "conta de agua", "agua", "internet", "gas", "iptu", "casa", "reforma"));
        CATEGORIAS_SAIDA.put("alimentacao", List.of(
                "alimentacao", "mercado", "supermercado", "pizza", "restaurante", "lanche",
                "ifood", "padaria", "feira", "comida", "almoco", "jantar", "cafe", "acai",
                "hortifruti", "acougue", "marmita"));
        CATEGORIAS_SAIDA.put("transporte", List.of(
                "transporte", "uber", "taxi", "onibus", "gasolina", "combustivel",
                "estacionamento", "metro", "passagem", "carro", "moto", "pedagio"));
        CATEGORIAS_SAIDA.put("saude", List.of(
                "saude", "farmacia", "remedio", "medico", "dentista", "exame", "academia",
                "plano de saude", "terapia", "psicologo", "hospital", "consulta"));
        CATEGORIAS_SAIDA.put("educacao", List.of(
                "educacao", "curso", "escola", "faculdade", "livro", "aula", "udemy",
                "alura", "mensalidade escolar", "material escolar"));
        CATEGORIAS_SAIDA.put("lazer", List.of(
                "lazer", "cinema", "show", "jogo", "viagem", "hotel", "bar", "cerveja",
                "festa", "praia", "teatro", "ingresso"));

        CATEGORIAS_ENTRADA.put("salario", List.of("salario", "holerite", "contracheque"));
        CATEGORIAS_ENTRADA.put("freelance", List.of("freelance", "freela"));
        CATEGORIAS_ENTRADA.put("investimento", List.of(
                "investimento", "dividendo", "dividendos", "juros", "rendimento", "cdb", "tesouro"));
        CATEGORIAS_ENTRADA.put("presente", List.of("presente", "aniversario"));
        CATEGORIAS_ENTRADA.put("reembolso", List.of("reembolso", "estorno", "devolucao"));
    }

    private final Clock clock;

    public InterpretadorLancamentoPorRegras(Clock clock) {
        this.clock = clock;
    }

    @Override
    public LancamentoInterpretado interpretar(String texto) {
        if (texto == null || texto.isBlank()) {
            throw new LancamentoInvalidoException(
                    "Escreva o lançamento, por exemplo: \"gastei 50 no mercado\".");
        }
        String original = texto.trim();
        if (original.length() > TEXTO_MAX) {
            throw new LancamentoInvalidoException(
                    "Texto muito longo (máximo de " + TEXTO_MAX + " caracteres).");
        }
        // Accent/case-insensitive matching, same length as the original so
        // match spans can be cut out of the original text afterwards.
        String normalizado = normalizar(original);

        LocalDate hoje = LocalDate.now(clock);
        DataExtraida data = extrairData(normalizado, hoje);
        ValorExtraido valor = extrairValor(data.textoSemData());
        TipoLancamento tipo = detectarTipo(normalizado);
        String categoria = detectarCategoria(normalizado, tipo);
        String descricao = montarDescricao(original, data, valor, tipo);

        return new LancamentoInterpretado(tipo, valor.valor(), categoria, descricao, data.data());
    }

    // ------------------------------------------------------------------ valor

    private record ValorExtraido(BigDecimal valor, int inicio, int fim) {}

    private ValorExtraido extrairValor(String texto) {
        if (Pattern.compile("-\\s*\\d").matcher(texto).find()) {
            throw new LancamentoInvalidoException("O valor deve ser positivo.");
        }
        // Malformed decimals ("50,999", "1.2000") must not be partially
        // matched into a different amount.
        if (Pattern.compile("\\d,\\d{3,}|\\d\\.\\d{4,}").matcher(texto).find()) {
            throw new LancamentoInvalidoException(
                    "Valor em formato inválido. Use por exemplo 50,90 ou 1.200,50.");
        }
        List<Candidato> candidatos = new ArrayList<>();
        Matcher m = VALOR.matcher(texto);
        while (m.find()) {
            // Snapshot the match: a Matcher is stateful and cannot be kept.
            candidatos.add(new Candidato(m.start(), m.end(), m.group(1), m.group(2), m.group(3)));
        }
        if (candidatos.isEmpty()) {
            throw new LancamentoInvalidoException(
                    "Não encontrei um valor. Exemplo: \"gastei 50 no mercado\".");
        }
        // A marked amount (R$, decimal/thousands separator, "mil"/"reais")
        // wins over bare integers, which are usually quantities
        // ("comprei 2 pizzas por R$ 50").
        List<Candidato> marcados = candidatos.stream().filter(Candidato::marcado).toList();
        List<Candidato> escolhiveis = marcados.isEmpty() ? candidatos : marcados;
        if (escolhiveis.size() > 1) {
            throw new LancamentoInvalidoException(
                    "Encontrei mais de um valor; informe apenas um por lançamento.");
        }
        Candidato escolhido = escolhiveis.get(0);
        BigDecimal valor = converter(escolhido.numero());
        String sufixo = escolhido.sufixo();
        if (sufixo != null && (sufixo.contains("mil") || sufixo.trim().equals("k"))) {
            valor = valor.multiply(BigDecimal.valueOf(1000));
        }
        valor = valor.setScale(2, RoundingMode.HALF_UP);
        if (valor.compareTo(BigDecimal.ZERO) <= 0) {
            throw new LancamentoInvalidoException("O valor deve ser maior que zero.");
        }
        if (valor.compareTo(VALOR_MAX) > 0) {
            throw new LancamentoInvalidoException("Valor acima do máximo permitido.");
        }
        return new ValorExtraido(valor, escolhido.inicio(), escolhido.fim());
    }

    private record Candidato(int inicio, int fim, String prefixo, String numero, String sufixo) {
        boolean marcado() {
            return prefixo != null || sufixo != null
                    || numero.contains(",") || numero.contains(".");
        }
    }

    /** "1.200,50" → 1200.50 · "1.200" → 1200 · "50,90"/"50.90" → 50.90 */
    private BigDecimal converter(String numero) {
        String limpo;
        if (numero.contains(",")) {
            limpo = numero.replace(".", "").replace(",", ".");
        } else if (numero.matches("\\d{1,3}(\\.\\d{3})+")) {
            limpo = numero.replace(".", "");
        } else {
            limpo = numero;
        }
        return new BigDecimal(limpo);
    }

    // ------------------------------------------------------------------- tipo

    private TipoLancamento detectarTipo(String normalizado) {
        Set<String> palavras = Set.of(normalizado.split("[^a-z0-9]+"));
        boolean saida = palavras.stream().anyMatch(VERBOS_SAIDA::contains);
        boolean entrada = palavras.stream().anyMatch(VERBOS_ENTRADA::contains);
        if (saida && entrada) {
            throw new LancamentoInvalidoException(
                    "Não ficou claro se é entrada ou saída; use um verbo só, como \"gastei\" ou \"recebi\".");
        }
        if (entrada) {
            return TipoLancamento.ENTRADA;
        }
        if (saida) {
            return TipoLancamento.SAIDA;
        }
        // No verb: salary-like nouns imply income; anything else is treated
        // as an expense ("mercado 50"), shown in the draft for confirmation.
        return palavras.stream().anyMatch(DICAS_ENTRADA::contains)
                ? TipoLancamento.ENTRADA
                : TipoLancamento.SAIDA;
    }

    // -------------------------------------------------------------- categoria

    private String detectarCategoria(String normalizado, TipoLancamento tipo) {
        Map<String, List<String>> mapa =
                tipo == TipoLancamento.ENTRADA ? CATEGORIAS_ENTRADA : CATEGORIAS_SAIDA;
        for (Map.Entry<String, List<String>> entrada : mapa.entrySet()) {
            for (String palavraChave : entrada.getValue()) {
                if (contemPalavra(normalizado, palavraChave)) {
                    return entrada.getKey();
                }
            }
        }
        return "outros";
    }

    private boolean contemPalavra(String texto, String palavraChave) {
        // Optional plural "s" so "pizzas" matches the "pizza" keyword.
        return Pattern.compile("(?<![a-z0-9])" + Pattern.quote(palavraChave) + "s?(?![a-z0-9])")
                .matcher(texto)
                .find();
    }

    // ------------------------------------------------------------------- data

    private record DataExtraida(LocalDate data, String textoSemData, int inicio, int fim) {}

    private DataExtraida extrairData(String normalizado, LocalDate hoje) {
        Matcher explicita = DATA_EXPLICITA.matcher(normalizado);
        if (explicita.find()) {
            int dia = Integer.parseInt(explicita.group(1));
            int mes = Integer.parseInt(explicita.group(2));
            int ano = explicita.group(3) == null
                    ? hoje.getYear()
                    : normalizarAno(Integer.parseInt(explicita.group(3)));
            LocalDate data;
            try {
                data = LocalDate.of(ano, mes, dia);
            } catch (DateTimeException e) {
                throw new LancamentoInvalidoException("Data inválida: " + explicita.group() + ".");
            }
            return new DataExtraida(data, apagar(normalizado, explicita.start(), explicita.end()),
                    explicita.start(), explicita.end());
        }
        for (Map.Entry<String, Integer> dica : DICAS_DATA.entrySet()) {
            Matcher m = Pattern.compile("(?<![a-z0-9])" + dica.getKey() + "(?![a-z0-9])")
                    .matcher(normalizado);
            if (m.find()) {
                return new DataExtraida(hoje.plusDays(dica.getValue()), normalizado, m.start(), m.end());
            }
        }
        return new DataExtraida(hoje, normalizado, -1, -1);
    }

    private int normalizarAno(int ano) {
        return ano < 100 ? 2000 + ano : ano;
    }

    // -------------------------------------------------------------- descrição

    private String montarDescricao(String original, DataExtraida data, ValorExtraido valor,
                                   TipoLancamento tipo) {
        char[] chars = original.toCharArray();
        apagar(chars, valor.inicio(), valor.fim());
        if (data.inicio() >= 0) {
            apagar(chars, data.inicio(), data.fim());
        }
        List<String> tokens = new ArrayList<>();
        for (String token : new String(chars).split("\\s+")) {
            String limpo = token.replaceAll("^[.,;:!?]+|[.,;:!?]+$", "");
            if (limpo.isBlank()) {
                continue;
            }
            String norm = normalizar(limpo);
            if (VERBOS_SAIDA.contains(norm) || VERBOS_ENTRADA.contains(norm)
                    || DICAS_DATA.containsKey(norm)) {
                continue;
            }
            tokens.add(limpo);
        }
        while (!tokens.isEmpty() && PREPOSICOES.contains(normalizar(tokens.get(0)))) {
            tokens.remove(0);
        }
        while (!tokens.isEmpty()
                && PREPOSICOES.contains(normalizar(tokens.get(tokens.size() - 1)))) {
            tokens.remove(tokens.size() - 1);
        }
        if (tokens.isEmpty()) {
            return tipo == TipoLancamento.ENTRADA ? "Receita" : "Despesa";
        }
        String descricao = String.join(" ", tokens);
        descricao = Character.toUpperCase(descricao.charAt(0)) + descricao.substring(1);
        return descricao.length() > 255 ? descricao.substring(0, 255).trim() : descricao;
    }

    private String apagar(String texto, int inicio, int fim) {
        char[] chars = texto.toCharArray();
        apagar(chars, inicio, fim);
        return new String(chars);
    }

    private void apagar(char[] chars, int inicio, int fim) {
        for (int i = Math.max(0, inicio); i < Math.min(chars.length, fim); i++) {
            chars[i] = ' ';
        }
    }

    /**
     * Lowercases and strips accents character by character, preserving the
     * string length so indexes stay valid for the original text.
     */
    static String normalizar(String texto) {
        StringBuilder sb = new StringBuilder(texto.length());
        for (char c : texto.toCharArray()) {
            String decomposto = Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD);
            char base = decomposto.isEmpty() ? c : decomposto.charAt(0);
            sb.append(Character.toLowerCase(base));
        }
        return sb.toString();
    }
}
