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
 * (two amounts, two different dates, both an income and an expense verb);
 * a phrase with no verb at all ("mercado 50") defaults to an expense, and
 * the caller always gets a draft to confirm before anything is persisted.
 * Composite pt-BR amounts are understood as one amount ("2 mil e 500",
 * "50 reais e 90 centavos", "1 milhão"), never silently truncated to
 * their first part.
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
                    + "(\\s*(?:milhoes|milhao|mil|k|reais|real|centavos|centavo)\\b)?"
                    + "(?![\\da-z]|[.,]\\d)");

    /** Any digit run with separators; each must be a well-formed pt-BR amount. */
    private static final Pattern TOKEN_NUMERICO = Pattern.compile("\\d[\\d.,]*\\d|\\d");
    private static final Pattern NUMERO_VALIDO = Pattern.compile(
            "\\d{1,3}(\\.\\d{3})+(,\\d{1,2})?|\\d+,\\d{1,2}|\\d+\\.\\d{1,2}|\\d+");
    /** A number followed by a unit/percent is a quantity, not money ("2,5 kg", "10%"). */
    private static final Pattern UNIDADE_APOS_NUMERO = Pattern.compile(
            "^\\s*(%|(?:kg|g|mg|ml|litros?|unidades?|un|metros?|km|horas?|minutos?)\\b)");

    private static final Pattern DATA_EXPLICITA =
            Pattern.compile("(?<!\\d)(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?(?!\\d)");
    private static final Pattern DATA_NOMEADA = Pattern.compile(
            "(?<![a-z0-9])(?:dia\\s+)?(\\d{1,2})\\s+de\\s+"
                    + "(janeiro|fevereiro|marco|abril|maio|junho|julho|agosto|setembro|outubro|novembro|dezembro)"
                    + "(?:\\s+de\\s+(\\d{4}))?(?!\\d)");
    /** "dia 5" is a date hint, never the amount. */
    private static final Pattern DIA_DO_MES =
            Pattern.compile("(?<![a-z0-9])dia\\s+(\\d{1,2})(?!\\d)");
    private static final Map<String, Integer> MESES = Map.ofEntries(
            Map.entry("janeiro", 1), Map.entry("fevereiro", 2), Map.entry("marco", 3),
            Map.entry("abril", 4), Map.entry("maio", 5), Map.entry("junho", 6),
            Map.entry("julho", 7), Map.entry("agosto", 8), Map.entry("setembro", 9),
            Map.entry("outubro", 10), Map.entry("novembro", 11), Map.entry("dezembro", 12));

    private static final Set<String> VERBOS_SAIDA =
            Set.of("gastei", "paguei", "comprei", "gasto", "despesa", "saiu", "debitou",
                    "quitei", "transferi", "pago", "paga");
    private static final Set<String> VERBOS_ENTRADA =
            Set.of("recebi", "ganhei", "entrou", "depositou", "creditou",
                    "vendi", "recebido", "recebida", "ganho");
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
        // Malformed amounts ("50,999", "50.90.10", "12.34,56") must not be
        // partially matched into a different amount.
        Matcher token = TOKEN_NUMERICO.matcher(texto);
        while (token.find()) {
            if (!NUMERO_VALIDO.matcher(token.group()).matches()) {
                throw new LancamentoInvalidoException(
                        "Valor em formato inválido. Use por exemplo 50,90 ou 1.200,50.");
            }
        }
        List<Candidato> candidatos = new ArrayList<>();
        Matcher m = VALOR.matcher(texto);
        while (m.find()) {
            if (m.group(1) == null
                    && UNIDADE_APOS_NUMERO.matcher(texto.substring(m.end())).find()) {
                continue; // quantity ("2,5 kg de carne por 40"), not money
            }
            // Snapshot the match: a Matcher is stateful and cannot be kept.
            candidatos.add(new Candidato(m.start(), m.end(), m.group(1), m.group(2), m.group(3), null));
        }
        candidatos = fundirCompostos(texto, candidatos);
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
        BigDecimal valor = escolhido.valorCalculado() != null
                ? escolhido.valorCalculado()
                : converter(escolhido.numero()).multiply(multiplicador(escolhido.sufixo()));
        valor = valor.setScale(2, RoundingMode.HALF_UP);
        if (valor.compareTo(BigDecimal.ZERO) <= 0) {
            throw new LancamentoInvalidoException("O valor deve ser maior que zero.");
        }
        if (valor.compareTo(VALOR_MAX) > 0) {
            throw new LancamentoInvalidoException("Valor acima do máximo permitido.");
        }
        return new ValorExtraido(valor, escolhido.inicio(), escolhido.fim());
    }

    /**
     * Merges composite amounts joined by "e" into a single candidate, so
     * "2 mil e 500" is 2500 (not 2000 with the 500 silently dropped) and
     * "50 reais e 90 centavos" is 50.90. Pairs that do not form a composite
     * ("paguei 100 e 50 de água") stay separate and are rejected later as
     * two amounts.
     */
    private List<Candidato> fundirCompostos(String texto, List<Candidato> candidatos) {
        List<Candidato> fundidos = new ArrayList<>();
        for (int i = 0; i < candidatos.size(); i++) {
            Candidato atual = candidatos.get(i);
            if (i + 1 < candidatos.size()) {
                Candidato proximo = candidatos.get(i + 1);
                String entre = texto.substring(atual.fim(), proximo.inicio());
                BigDecimal soma = somaComposta(atual, proximo);
                if (soma != null && entre.matches("\\s+e\\s+")) {
                    fundidos.add(new Candidato(atual.inicio(), proximo.fim(),
                            atual.prefixo(), atual.numero(), atual.sufixo(), soma));
                    i++;
                    continue;
                }
            }
            fundidos.add(atual);
        }
        return fundidos;
    }

    /** Sum of a composite pair, or {@code null} when the pair is not composite. */
    private BigDecimal somaComposta(Candidato a, Candidato b) {
        String sufixoA = sufixoLimpo(a);
        String sufixoB = sufixoLimpo(b);
        BigDecimal valorA = converter(a.numero()).multiply(multiplicador(a.sufixo()));
        BigDecimal valorB = converter(b.numero()).multiply(multiplicador(b.sufixo()));
        boolean aMil = sufixoA.equals("mil") || sufixoA.equals("k");
        boolean aMilhao = sufixoA.equals("milhao") || sufixoA.equals("milhoes");
        if (b.prefixo() != null) {
            return null;
        }
        if (sufixoB.equals("centavo") || sufixoB.equals("centavos")) {
            BigDecimal centavos = converter(b.numero());
            boolean inteiro = centavos.stripTrailingZeros().scale() <= 0;
            return inteiro && centavos.compareTo(BigDecimal.valueOf(100)) < 0
                    && !sufixoA.startsWith("centavo")
                    ? valorA.add(valorB) : null;
        }
        if (aMil && sufixoB.isEmpty()
                && converter(b.numero()).compareTo(BigDecimal.valueOf(1000)) < 0) {
            return valorA.add(valorB);
        }
        if (aMilhao && (sufixoB.equals("mil") || sufixoB.equals("k"))) {
            return valorA.add(valorB);
        }
        return null;
    }

    private String sufixoLimpo(Candidato c) {
        return c.sufixo() == null ? "" : c.sufixo().trim();
    }

    /** "milhão" ×1.000.000 · "mil"/"k" ×1.000 · "centavos" ÷100 · otherwise ×1. */
    private BigDecimal multiplicador(String sufixo) {
        if (sufixo == null) {
            return BigDecimal.ONE;
        }
        String limpo = sufixo.trim();
        if (limpo.equals("milhao") || limpo.equals("milhoes")) {
            return BigDecimal.valueOf(1_000_000);
        }
        if (limpo.equals("mil") || limpo.equals("k")) {
            return BigDecimal.valueOf(1000);
        }
        if (limpo.equals("centavo") || limpo.equals("centavos")) {
            return new BigDecimal("0.01");
        }
        return BigDecimal.ONE;
    }

    private record Candidato(int inicio, int fim, String prefixo, String numero, String sufixo,
                             BigDecimal valorCalculado) {
        boolean marcado() {
            return valorCalculado != null || prefixo != null || sufixo != null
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
        // HashSet, not Set.of: repeated words ("conta de luz de dezembro")
        // would make Set.of throw on the duplicate element.
        Set<String> palavras = new java.util.HashSet<>(List.of(normalizado.split("[^a-z0-9]+")));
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

    private record Trecho(int inicio, int fim) {}

    private record DataExtraida(LocalDate data, String textoSemData, List<Trecho> trechos) {}

    private record DataAchada(LocalDate data, Trecho trecho) {}

    /**
     * Finds every date expression (dd/MM[/yyyy], "5 de dezembro [de 2026]",
     * "dia 5", hoje/ontem/anteontem). Two expressions naming different
     * dates are ambiguous and rejected instead of silently picking one;
     * repeating the same date is fine. Explicit years are sanity-bounded
     * (2000..next year) so "05/01/99" is an error, not the year 2099.
     */
    private DataExtraida extrairData(String normalizado, LocalDate hoje) {
        List<DataAchada> achadas = new ArrayList<>();

        Matcher explicita = DATA_EXPLICITA.matcher(normalizado);
        while (explicita.find()) {
            int dia = Integer.parseInt(explicita.group(1));
            int mes = Integer.parseInt(explicita.group(2));
            int ano = explicita.group(3) == null
                    ? hoje.getYear()
                    : normalizarAno(Integer.parseInt(explicita.group(3)));
            achadas.add(new DataAchada(
                    montarData(ano, mes, dia, explicita.group(), hoje),
                    new Trecho(explicita.start(), explicita.end())));
        }
        Matcher nomeada = DATA_NOMEADA.matcher(normalizado);
        while (nomeada.find()) {
            int dia = Integer.parseInt(nomeada.group(1));
            int mes = MESES.get(nomeada.group(2));
            int ano = nomeada.group(3) == null ? hoje.getYear() : Integer.parseInt(nomeada.group(3));
            achadas.add(new DataAchada(
                    montarData(ano, mes, dia, nomeada.group(), hoje),
                    new Trecho(nomeada.start(), nomeada.end())));
        }
        Matcher diaDoMes = DIA_DO_MES.matcher(normalizado);
        while (diaDoMes.find()) {
            Trecho trecho = new Trecho(diaDoMes.start(), diaDoMes.end());
            if (achadas.stream().anyMatch(a -> sobrepoe(a.trecho(), trecho))) {
                continue; // "dia 5 de dezembro" already captured as a named date
            }
            int dia = Integer.parseInt(diaDoMes.group(1));
            achadas.add(new DataAchada(
                    montarData(hoje.getYear(), hoje.getMonthValue(), dia, diaDoMes.group(), hoje),
                    trecho));
        }
        for (Map.Entry<String, Integer> dica : DICAS_DATA.entrySet()) {
            Matcher m = Pattern.compile("(?<![a-z0-9])" + dica.getKey() + "(?![a-z0-9])")
                    .matcher(normalizado);
            while (m.find()) {
                achadas.add(new DataAchada(hoje.plusDays(dica.getValue()),
                        new Trecho(m.start(), m.end())));
            }
        }

        if (achadas.isEmpty()) {
            return new DataExtraida(hoje, normalizado, List.of());
        }
        LocalDate data = achadas.get(0).data();
        if (achadas.stream().anyMatch(a -> !a.data().equals(data))) {
            throw new LancamentoInvalidoException(
                    "Encontrei mais de uma data; informe apenas uma por lançamento.");
        }
        List<Trecho> trechos = achadas.stream().map(DataAchada::trecho).toList();
        char[] chars = normalizado.toCharArray();
        trechos.forEach(t -> apagar(chars, t.inicio(), t.fim()));
        return new DataExtraida(data, new String(chars), trechos);
    }

    private boolean sobrepoe(Trecho a, Trecho b) {
        return a.inicio() < b.fim() && b.inicio() < a.fim();
    }

    private LocalDate montarData(int ano, int mes, int dia, String trecho, LocalDate hoje) {
        if (ano < 2000 || ano > hoje.getYear() + 1) {
            throw new LancamentoInvalidoException(
                    "Data inválida: " + trecho + ". Informe o ano com 4 dígitos.");
        }
        try {
            return LocalDate.of(ano, mes, dia);
        } catch (DateTimeException e) {
            throw new LancamentoInvalidoException("Data inválida: " + trecho + ".");
        }
    }

    private int normalizarAno(int ano) {
        return ano < 100 ? 2000 + ano : ano;
    }

    // -------------------------------------------------------------- descrição

    private String montarDescricao(String original, DataExtraida data, ValorExtraido valor,
                                   TipoLancamento tipo) {
        char[] chars = original.toCharArray();
        apagar(chars, valor.inicio(), valor.fim());
        data.trechos().forEach(t -> apagar(chars, t.inicio(), t.fim()));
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
