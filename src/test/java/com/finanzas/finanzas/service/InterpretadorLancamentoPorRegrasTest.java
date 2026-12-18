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

    @Test
    void milhaoECentavosNaoSaoTruncados() {
        // Regression: these used to parse as 1.00 and 50.00 respectively.
        assertLancamento("recebi 1 milhão de salário", TipoLancamento.ENTRADA, "1000000.00",
                "salario", "Salário", HOJE);
        assertLancamento("gastei 50 centavos no mercado", TipoLancamento.SAIDA, "0.50",
                "alimentacao", "Mercado", HOJE);
        assertLancamento("recebi 1 milhão e 500 mil de investimento",
                TipoLancamento.ENTRADA, "1500000.00", "investimento", "Investimento", HOJE);
    }

    @Test
    void valoresCompostosComE() {
        // Regression: the part after "e" used to be silently dropped.
        assertLancamento("gastei 2 mil e 500 no carro", TipoLancamento.SAIDA, "2500.00",
                "transporte", "Carro", HOJE);
        assertLancamento("gastei 50 reais e 90 centavos no mercado", TipoLancamento.SAIDA,
                "50.90", "alimentacao", "Mercado", HOJE);
        assertLancamento("gastei 50 e 90 centavos no mercado", TipoLancamento.SAIDA,
                "50.90", "alimentacao", "Mercado", HOJE);
    }

    @Test
    void vendaERecebidoSaoEntrada() {
        assertLancamento("vendi a bike por 800", TipoLancamento.ENTRADA, "800.00",
                "outros", "Bike", HOJE);
        assertLancamento("aluguel recebido 1500", TipoLancamento.ENTRADA, "1500.00",
                "outros", "Aluguel", HOJE);
    }

    @Test
    void diaDoMesEDataNomeada() {
        assertLancamento("paguei 1200 de aluguel dia 5", TipoLancamento.SAIDA, "1200.00",
                "moradia", "Aluguel", LocalDate.of(2026, 12, 5));
        assertLancamento("gastei 100 no mercado dia 10 de dezembro", TipoLancamento.SAIDA,
                "100.00", "alimentacao", "Mercado", LocalDate.of(2026, 12, 10));
        assertLancamento("gastei 100 no mercado em 10 de novembro de 2026",
                TipoLancamento.SAIDA, "100.00", "alimentacao", "Mercado",
                LocalDate.of(2026, 11, 10));
    }

    @Test
    void quantidadeComUnidadeEPercentualNaoSaoValor() {
        assertLancamento("comprei 2,5 kg de carne por 40", TipoLancamento.SAIDA, "40.00",
                "outros", "2,5 kg de carne", HOJE);
        assertLancamento("paguei 90 com desconto de 10% no mercado", TipoLancamento.SAIDA,
                "90.00", "alimentacao", "Desconto de 10% no mercado", HOJE);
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
    void valorMalformadoNaoEhParcialmenteInterpretado() {
        // Regression: "50.90.10" used to parse as 90.10.
        assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("gastei 50.90.10 no mercado"));
        assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("gastei 12.34,56 no mercado"));
    }

    @Test
    void diaDoMesSemValorNaoViraValor() {
        // Regression: "dia 5" used to become an amount of 5.00.
        assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("paguei o aluguel dia 5"));
    }

    @Test
    void duasDatasDiferentesSaoAmbiguas() {
        assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("gastei 50 hoje ontem no mercado"));
        assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("gastei 50 no mercado 10/12 ontem"));
    }

    @Test
    void anoDeDoisDigitosAbsurdoEhRejeitado() {
        // 05/01/99 must not silently become the year 2099.
        assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("gastei 50 no mercado 05/01/99"));
    }

    @Test
    void textoMuitoLongo() {
        assertThrows(LancamentoInvalidoException.class,
                () -> interpretador.interpretar("gastei 50 " + "x".repeat(300)));
    }
}
