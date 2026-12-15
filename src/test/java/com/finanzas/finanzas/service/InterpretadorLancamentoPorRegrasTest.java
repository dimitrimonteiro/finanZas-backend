package com.finanzas.finanzas.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InterpretadorLancamentoPorRegrasTest {

    private static final LocalDate HOJE = LocalDate.of(2026, 12, 15);
    private final InterpretadorLancamento interpretador = new InterpretadorLancamentoPorRegras(
            Clock.fixed(HOJE.atStartOfDay(ZoneId.of("America/Sao_Paulo")).toInstant(),
                    ZoneId.of("America/Sao_Paulo")));

    private void assertLancamento(String texto, TipoLancamento tipo, String valor,
                                  String categoria, String descricao, LocalDate data) {
        LancamentoInterpretado l = interpretador.interpretar(texto);
        assertEquals(tipo, l.tipo(), texto);
        assertEquals(new BigDecimal(valor), l.valor(), texto);
        assertEquals(categoria, l.categoria(), texto);
        assertEquals(descricao, l.descricao(), texto);
        assertEquals(data, l.data(), texto);
    }

    @Test
    void gastoSimplesComCategoria() {
        assertLancamento("gastei 50 no mercado", TipoLancamento.SAIDA, "50.00",
                "alimentacao", "Mercado", HOJE);
    }

    @Test
    void valorComCentavosVirgula() {
        assertLancamento("comprei pizza 50,90", TipoLancamento.SAIDA, "50.90",
                "alimentacao", "Pizza", HOJE);
    }

    @Test
    void valorComRealEMilharEOntem() {
        assertLancamento("paguei R$ 1.200 de aluguel ontem", TipoLancamento.SAIDA, "1200.00",
                "moradia", "Aluguel", HOJE.minusDays(1));
    }

    @Test
    void salarioEhEntrada() {
        assertLancamento("recebi 3000 de salário", TipoLancamento.ENTRADA, "3000.00",
                "salario", "Salário", HOJE);
    }

    @Test
    void salarioSemVerboEhEntrada() {
        assertLancamento("salário 5.500,00", TipoLancamento.ENTRADA, "5500.00",
                "salario", "Salário", HOJE);
    }

    @Test
    void freelanceEhEntrada() {
        assertLancamento("ganhei 200 de freelance", TipoLancamento.ENTRADA, "200.00",
                "freelance", "Freelance", HOJE);
    }

    @Test
    void semVerboAssumeSaida() {
        assertLancamento("mercado 50", TipoLancamento.SAIDA, "50.00",
                "alimentacao", "Mercado", HOJE);
    }

    @Test
    void transporteEAssinaturaESaude() {
        assertLancamento("gastei 35 no uber", TipoLancamento.SAIDA, "35.00",
                "transporte", "Uber", HOJE);
        assertLancamento("paguei 39,90 de netflix", TipoLancamento.SAIDA, "39.90",
                "assinaturas", "Netflix", HOJE);
        assertLancamento("comprei remédio na farmácia 80", TipoLancamento.SAIDA, "80.00",
                "saude", "Remédio na farmácia", HOJE);
    }

    @Test
    void descricaoPreservaPalavrasDoMeio() {
        assertLancamento("paguei a conta de luz 150", TipoLancamento.SAIDA, "150.00",
                "moradia", "Conta de luz", HOJE);
    }

    @Test
    void quantidadeNaoConfundeComValorMarcado() {
        assertLancamento("comprei 2 pizzas por R$ 50", TipoLancamento.SAIDA, "50.00",
                "alimentacao", "2 pizzas", HOJE);
    }

    @Test
    void sufixoMil() {
        assertLancamento("recebi 2 mil de freelance", TipoLancamento.ENTRADA, "2000.00",
                "freelance", "Freelance", HOJE);
        assertLancamento("gastei 1,5 mil no hotel", TipoLancamento.SAIDA, "1500.00",
                "lazer", "Hotel", HOJE);
    }

    @Test
    void dataExplicitaEAnteontem() {
        assertLancamento("gastei 100 no mercado 10/12", TipoLancamento.SAIDA, "100.00",
                "alimentacao", "Mercado", LocalDate.of(2026, 12, 10));
        assertLancamento("gastei 100 no mercado anteontem", TipoLancamento.SAIDA, "100.00",
                "alimentacao", "Mercado", HOJE.minusDays(2));
    }

    @Test
    void categoriaDesconhecidaViraOutrosEDescricaoGenerica() {
        assertLancamento("gastei 42", TipoLancamento.SAIDA, "42.00",
                "outros", "Despesa", HOJE);
        assertLancamento("recebi 42", TipoLancamento.ENTRADA, "42.00",
                "outros", "Receita", HOJE);
    }

    @Test
    void reembolsoEInvestimento() {
        assertLancamento("recebi reembolso de 120", TipoLancamento.ENTRADA, "120.00",
                "reembolso", "Reembolso", HOJE);
        assertLancamento("entrou 85 de dividendos", TipoLancamento.ENTRADA, "85.00",
                "investimento", "Dividendos", HOJE);
    }

    // ---------------------------------------------------------------- inválidos

    @Test
    void textoVazioOuNulo() {
        assertThrows(LancamentoInvalidoException.class, () -> interpretador.interpretar(null));
        assertThrows(LancamentoInvalidoException.class, () -> interpretador.interpretar("  "));
    }

    @Test
    void semValor() {
        LancamentoInvalidoException e = assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("gastei no mercado"));
        assertTrue(e.getMessage().contains("valor"));
    }

    @Test
    void valorZeroOuNegativo() {
        assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("gastei 0 no mercado"));
        assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("gastei -50 no mercado"));
    }

    @Test
    void doisValoresSaoAmbiguos() {
        assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("gastei 50 e 30 no mercado"));
        assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("paguei R$ 50 e R$ 30"));
    }

    @Test
    void verbosContraditoriosSaoAmbiguos() {
        assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("recebi e gastei 50"));
    }

    @Test
    void formatoDeValorInvalido() {
        assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("gastei 50,999 no mercado"));
    }

    @Test
    void dataInvalida() {
        assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("gastei 50 no mercado 32/13"));
    }

    @Test
    void textoMuitoLongo() {
        assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("gastei 50 " + "x".repeat(300)));
    }
}
