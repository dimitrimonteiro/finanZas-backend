package com.finanzas.finanzas.service;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.regex.Pattern;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * CSV export/import of transactions (LGPD data portability).
 *
 * <p>Format — one header row plus one row per transaction:
 * <pre>tipo,descricao,categoria,valor,data
 * saida,Mercado,alimentacao,50.90,2026-12-15</pre>
 * Export always uses comma delimiter, ISO dates and dot decimals, with
 * RFC 4180 quoting. Import is more forgiving: semicolon delimiter (Excel
 * pt-BR), decimal comma, pt-BR thousands ({@code 1.200} = 1200) and
 * {@code dd/MM/yyyy} dates are accepted, columns may be reordered, and
 * invalid rows are reported instead of aborting the whole file. Dates and
 * amounts are validated strictly — {@code 31/02/2026} is an error row, not
 * February 28th, and {@code 50,999} is rejected instead of being rounded
 * to 51.00 — because silently "fixing" money data corrupts it. Goal
 * contributions export with the reserved {@code metas} category and
 * import back as plain {@code outros} expenses (the goal link itself is
 * not part of the format), so an export → import round-trip preserves
 * every amount. Ownership is never read from the file — the controller
 * forces the current user on every imported row.
 */
@Service
public class TransacaoCsvService {

    public record TransacaoCsv(TipoLancamento tipo, String descricao, String categoria,
                               BigDecimal valor, LocalDate data) {}

    public record ErroLinha(int linha, String motivo) {}

    public record ResultadoAnalise(List<TransacaoCsv> validas, List<ErroLinha> erros) {}

    public static final int MAX_LINHAS = 5000;
    private static final BigDecimal VALOR_MAX = new BigDecimal("999999999.99");
    /** STRICT so 31/02 is an error instead of being adjusted to 28/02. */
    private static final DateTimeFormatter DATA_BR = DateTimeFormatter
            .ofPattern("d/M/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final Pattern DATA_BR_FORMATO = Pattern.compile("\\d{1,2}/\\d{1,2}/\\d{4}");
    /** Same well-formed pt-BR amounts the quick-add parser accepts; nothing is rounded. */
    private static final Pattern VALOR_FORMATO = Pattern.compile(
            "\\d{1,3}(\\.\\d{3})+(,\\d{1,2})?|\\d+,\\d{1,2}|\\d+\\.\\d{1,2}|\\d+");
    private static final Set<String> CATEGORIAS_ENTRADA = Set.of(
            "salario", "freelance", "investimento", "presente", "reembolso", "outros");
    private static final Set<String> CATEGORIAS_SAIDA = Set.of(
            "moradia", "alimentacao", "transporte", "lazer", "saude", "educacao",
            "assinaturas", "outros");

    // ----------------------------------------------------------------- export

    public String gerar(List<TransacaoCsv> transacoes) {
        StringBuilder csv = new StringBuilder("tipo,descricao,categoria,valor,data\n");
        transacoes.stream()
                .sorted(Comparator.comparing(TransacaoCsv::data)
                        .thenComparing(t -> t.tipo().valorApi())
                        .thenComparing(t -> t.descricao() == null ? "" : t.descricao()))
                .forEach(t -> csv
                        .append(t.tipo().valorApi()).append(',')
                        .append(escapar(t.descricao())).append(',')
                        .append(escapar(t.categoria())).append(',')
                        .append(t.valor().setScale(2, RoundingMode.HALF_UP).toPlainString()).append(',')
                        .append(t.data()).append('\n'));
        return csv.toString();
    }

    /**
     * RFC 4180 quoting plus a spreadsheet formula-injection guard: a cell
     * starting with =, +, - or @ is prefixed with a single quote so Excel /
     * Sheets show it as text instead of executing it. Import strips the
     * guard back off, keeping the round-trip lossless.
     */
    private String escapar(String valor) {
        if (valor == null) {
            return "";
        }
        String celula = valor;
        // Guard even when the formula hides behind leading spaces/tabs, and
        // when the text itself starts with the guard quote ("'=x"), so the
        // import side can strip exactly one quote back off.
        String semEspacos = celula.replaceFirst("^[ \\t\\r]+", "");
        boolean pareceFormula = !semEspacos.isEmpty()
                && "=+-@".indexOf(semEspacos.charAt(0)) >= 0;
        boolean jaComGuarda = celula.length() > 1 && celula.charAt(0) == '\''
                && "=+-@".indexOf(celula.charAt(1)) >= 0;
        if (pareceFormula || jaComGuarda) {
            celula = "'" + celula;
        }
        if (celula.contains(",") || celula.contains("\"")
                || celula.contains("\n") || celula.contains("\r")) {
            celula = "\"" + celula.replace("\"", "\"\"") + "\"";
        }
        return celula;
    }

    // ----------------------------------------------------------------- import

    /**
     * @throws IllegalArgumentException if the file is empty, has no usable
     *                                  header, or exceeds {@link #MAX_LINHAS}
     *                                  data rows; per-row problems are
     *                                  collected in the result instead
     */
    public ResultadoAnalise analisar(String conteudo) {
        if (conteudo == null || conteudo.isBlank()) {
            throw new IllegalArgumentException("Arquivo CSV vazio.");
        }
        String texto = conteudo.startsWith("\uFEFF") ? conteudo.substring(1) : conteudo;
        char delimitador = detectarDelimitador(texto);
        List<Registro> registros = parsear(texto, delimitador);
        if (registros.isEmpty()) {
            throw new IllegalArgumentException("Arquivo CSV vazio.");
        }

        Map<String, Integer> colunas = mapearCabecalho(registros.get(0).campos());
        List<Registro> linhas = registros.subList(1, registros.size());
        if (linhas.size() > MAX_LINHAS) {
            throw new IllegalArgumentException(
                    "Arquivo excede o limite de " + MAX_LINHAS + " linhas.");
        }

        List<TransacaoCsv> validas = new ArrayList<>();
        List<ErroLinha> erros = new ArrayList<>();
        for (Registro linha : linhas) {
            try {
                validas.add(converter(linha.campos(), colunas));
            } catch (IllegalArgumentException e) {
                erros.add(new ErroLinha(linha.numero(), e.getMessage()));
            }
        }
        return new ResultadoAnalise(validas, erros);
    }

    private TransacaoCsv converter(List<String> campos, Map<String, Integer> colunas) {
        String tipoTexto = normalizar(campo(campos, colunas, "tipo"));
        TipoLancamento tipo = switch (tipoTexto) {
            case "entrada" -> TipoLancamento.ENTRADA;
            case "saida" -> TipoLancamento.SAIDA;
            default -> throw new IllegalArgumentException(
                    "tipo inválido: \"" + campo(campos, colunas, "tipo") + "\" (use entrada ou saida).");
        };

        BigDecimal valor = parseValor(campo(campos, colunas, "valor"));
        LocalDate data = parseData(campo(campos, colunas, "data"));

        String categoria = normalizar(campo(campos, colunas, "categoria"));
        if (categoria.isBlank()) {
            categoria = "outros";
        }
        if (tipo == TipoLancamento.SAIDA && categoria.equals("metas")) {
            // Exported goal contributions: keep the money, drop the goal
            // link (same semantics as deleting the goal in the app).
            categoria = "outros";
        }
        Set<String> permitidas = tipo == TipoLancamento.ENTRADA
                ? CATEGORIAS_ENTRADA : CATEGORIAS_SAIDA;
        if (!permitidas.contains(categoria)) {
            throw new IllegalArgumentException(
                    "categoria inválida para " + tipo.valorApi() + ": \"" + categoria + "\".");
        }

        String descricao = removerGuardaFormula(campo(campos, colunas, "descricao").trim());
        if (descricao.length() > 255) {
            throw new IllegalArgumentException("descricao excede 255 caracteres.");
        }
        return new TransacaoCsv(tipo, descricao.isEmpty() ? null : descricao, categoria, valor, data);
    }

    private BigDecimal parseValor(String texto) {
        String limpo = texto.trim().replace("R$", "").replace(" ", "");
        if (!VALOR_FORMATO.matcher(limpo).matches()) {
            throw new IllegalArgumentException("valor inválido: \"" + texto
                    + "\" (use por exemplo 50,90 ou 1.200,50).");
        }
        String normalizado;
        if (limpo.contains(",")) {
            normalizado = limpo.replace(".", "").replace(",", ".");
        } else if (limpo.matches("\\d{1,3}(\\.\\d{3})+")) {
            normalizado = limpo.replace(".", ""); // pt-BR thousands: 1.200 = 1200
        } else {
            normalizado = limpo;
        }
        BigDecimal valor = new BigDecimal(normalizado).setScale(2, RoundingMode.HALF_UP);
        if (valor.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("valor deve ser maior que zero: \"" + texto + "\".");
        }
        if (valor.compareTo(VALOR_MAX) > 0) {
            throw new IllegalArgumentException("valor acima do máximo permitido: \"" + texto + "\".");
        }
        return valor;
    }

    private LocalDate parseData(String texto) {
        String limpo = texto.trim();
        try {
            if (limpo.contains("/")) {
                if (!DATA_BR_FORMATO.matcher(limpo).matches()) {
                    throw new DateTimeParseException("formato", limpo, 0);
                }
                return LocalDate.parse(limpo, DATA_BR);
            }
            return LocalDate.parse(limpo);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(
                    "data inválida: \"" + texto + "\" (use YYYY-MM-DD ou DD/MM/YYYY).");
        }
    }

    private Map<String, Integer> mapearCabecalho(List<String> cabecalho) {
        Map<String, Integer> colunas = new java.util.HashMap<>();
        for (int i = 0; i < cabecalho.size(); i++) {
            colunas.putIfAbsent(normalizar(cabecalho.get(i)), i);
        }
        for (String obrigatoria : List.of("tipo", "valor", "data")) {
            if (!colunas.containsKey(obrigatoria)) {
                throw new IllegalArgumentException(
                        "Cabeçalho CSV deve conter ao menos as colunas tipo, valor e data "
                        + "(descricao e categoria são opcionais).");
            }
        }
        return colunas;
    }

    private String campo(List<String> campos, Map<String, Integer> colunas, String nome) {
        Integer indice = colunas.get(nome);
        if (indice == null || indice >= campos.size() || campos.get(indice) == null) {
            return "";
        }
        return campos.get(indice);
    }

    private char detectarDelimitador(String texto) {
        String primeiraLinha = texto.lines().findFirst().orElse("");
        return primeiraLinha.contains(";") && !primeiraLinha.contains(",") ? ';' : ',';
    }

    private String normalizar(String valor) {
        return InterpretadorLancamentoPorRegras.normalizar(valor == null ? "" : valor.trim());
    }

    private String removerGuardaFormula(String descricao) {
        if (descricao.length() > 1 && descricao.charAt(0) == '\'') {
            String resto = descricao.substring(1).replaceFirst("^[ \\t\\r]+", "");
            boolean formula = !resto.isEmpty() && "=+-@".indexOf(resto.charAt(0)) >= 0;
            boolean literalComGuarda = resto.length() > 1 && resto.charAt(0) == '\''
                    && "=+-@".indexOf(resto.charAt(1)) >= 0;
            if (formula || literalComGuarda) {
                return descricao.substring(1);
            }
        }
        return descricao;
    }

    // ------------------------------------------------------------- CSV parser

    private record Registro(int numero, List<String> campos) {}

    /** Minimal RFC 4180 parser: quoted fields, doubled quotes, CRLF, embedded newlines. */
    private List<Registro> parsear(String texto, char delimitador) {
        List<Registro> registros = new ArrayList<>();
        List<String> campos = new ArrayList<>();
        StringBuilder campo = new StringBuilder();
        boolean entreAspas = false;
        int linhaAtual = 1;
        int linhaDoRegistro = 1;

        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if (entreAspas) {
                if (c == '"') {
                    if (i + 1 < texto.length() && texto.charAt(i + 1) == '"') {
                        campo.append('"');
                        i++;
                    } else {
                        entreAspas = false;
                    }
                } else {
                    if (c == '\n') {
                        linhaAtual++;
                    }
                    campo.append(c);
                }
            } else if (c == '"' && campo.isEmpty()) {
                entreAspas = true;
            } else if (c == delimitador) {
                campos.add(campo.toString());
                campo.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < texto.length() && texto.charAt(i + 1) == '\n') {
                    i++;
                }
                campos.add(campo.toString());
                campo.setLength(0);
                if (!ehLinhaVazia(campos)) {
                    registros.add(new Registro(linhaDoRegistro, List.copyOf(campos)));
                }
                campos.clear();
                linhaAtual++;
                linhaDoRegistro = linhaAtual;
            } else {
                campo.append(c);
            }
        }
        if (entreAspas) {
            throw new IllegalArgumentException("CSV malformado: aspas não fechadas.");
        }
        campos.add(campo.toString());
        if (!ehLinhaVazia(campos)) {
            registros.add(new Registro(linhaDoRegistro, List.copyOf(campos)));
        }
        return registros;
    }

    private boolean ehLinhaVazia(List<String> campos) {
        return campos.stream().allMatch(c -> c == null || c.isBlank());
    }
}
