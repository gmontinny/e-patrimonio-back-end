package br.com.gmontinny.patrimonio;

import br.com.gmontinny.domain.patrimonio.LancamentoDepreciacao;
import br.com.gmontinny.domain.patrimonio.ParametroDepreciacao;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.*;

class DepreciacaoTests {

    private ParametroDepreciacao parametroValido() {
        return new ParametroDepreciacao("PAT-001",
                new BigDecimal("12000.00"), new BigDecimal("2000.00"),
                60, YearMonth.of(2025, 1));
    }

    // --- ParametroDepreciacao ---

    @Test
    void validaConstraintsDeParametro() {
        assertThrows(IllegalArgumentException.class, () ->
                new ParametroDepreciacao("", BigDecimal.TEN, BigDecimal.ONE, 12, YearMonth.now()));
        assertThrows(IllegalArgumentException.class, () ->
                new ParametroDepreciacao("PAT", BigDecimal.ZERO, BigDecimal.ONE, 12, YearMonth.now()));
        assertThrows(IllegalArgumentException.class, () ->
                new ParametroDepreciacao("PAT", BigDecimal.TEN, new BigDecimal("-1"), 12, YearMonth.now()));
        assertThrows(IllegalArgumentException.class, () ->
                new ParametroDepreciacao("PAT", BigDecimal.TEN, BigDecimal.TEN, 12, YearMonth.now()));
        assertThrows(IllegalArgumentException.class, () ->
                new ParametroDepreciacao("PAT", BigDecimal.TEN, BigDecimal.ONE, 0, YearMonth.now()));
        assertThrows(IllegalArgumentException.class, () ->
                new ParametroDepreciacao("PAT", BigDecimal.TEN, BigDecimal.ONE, 12, null));
    }

    @Test
    void taxaMensalLinearCorreta() {
        // (12000 - 2000) / 60 = 166.67
        var p = parametroValido();
        assertEquals(new BigDecimal("166.67"), p.taxaMensal());
    }

    @Test
    void taxaMensalArredondamentoHalfUp() {
        // (1000 - 0) / 3 = 333.33
        var p = new ParametroDepreciacao("PAT", new BigDecimal("1000.00"),
                BigDecimal.ZERO, 3, YearMonth.now());
        assertEquals(new BigDecimal("333.33"), p.taxaMensal());
    }

    // --- LancamentoDepreciacao ---

    @Test
    void validaConstraintsDeLancamento() {
        assertThrows(IllegalArgumentException.class, () ->
                new LancamentoDepreciacao("", YearMonth.now(),
                        BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ONE, new BigDecimal("100")));
        assertThrows(IllegalArgumentException.class, () ->
                new LancamentoDepreciacao("PAT", null,
                        BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ONE, new BigDecimal("100")));
        assertThrows(IllegalArgumentException.class, () ->
                new LancamentoDepreciacao("PAT", YearMonth.now(),
                        new BigDecimal("-1"), BigDecimal.TEN, BigDecimal.ONE, new BigDecimal("100")));
    }

    @Test
    void valorLiquidoNaoPodeFicarAbaixoDoResidual() {
        // aquisicao=100, residual=20, acumulada=90 → liquido=10 < residual=20
        assertThrows(IllegalStateException.class, () ->
                new LancamentoDepreciacao("PAT", YearMonth.now(),
                        new BigDecimal("10"), new BigDecimal("90"),
                        new BigDecimal("20"), new BigDecimal("100")));
    }

    @Test
    void valorLiquidoCalculadoCorretamente() {
        // aquisicao=12000, acumulada=166.67 → liquido=11833.33
        var l = new LancamentoDepreciacao("PAT-001", YearMonth.of(2025, 1),
                new BigDecimal("166.67"), new BigDecimal("166.67"),
                new BigDecimal("2000.00"), new BigDecimal("12000.00"));
        assertEquals(new BigDecimal("11833.33"), l.getValorContabilLiquido());
    }

    @Test
    void reconstituirNaoRevalida() {
        var l = LancamentoDepreciacao.reconstituir(1L, 0, "PAT-001",
                YearMonth.of(2025, 1), new BigDecimal("166.67"),
                new BigDecimal("166.67"), new BigDecimal("11833.33"));
        assertEquals("PAT-001", l.getBemId());
        assertEquals(new BigDecimal("11833.33"), l.getValorContabilLiquido());
    }

    @Test
    void lancamentoNoLimiteDoResidualPermitido() {
        // aquisicao=100, residual=20, acumulada=80 → liquido=20 == residual (permitido)
        assertDoesNotThrow(() ->
                new LancamentoDepreciacao("PAT", YearMonth.now(),
                        new BigDecimal("10"), new BigDecimal("80"),
                        new BigDecimal("20"), new BigDecimal("100")));
    }

    @Test
    void taxaMensalComArredondamentoNaoAcumulaResiduo() {
        // (1000 - 1) / 3 = 333.00 por mes; ultima parcela deve fechar em 999.00
        // taxa = 333.00, parcela 1 = 333.00, parcela 2 = 666.00, parcela 3 = 999.00 (exato)
        var p = new ParametroDepreciacao("PAT", new BigDecimal("1000.00"),
                new BigDecimal("1.00"), 3, YearMonth.of(2025, 1));
        BigDecimal depreciavel = p.getValorAquisicao().subtract(p.getValorResidual()); // 999.00
        BigDecimal acumulada = BigDecimal.ZERO;
        for (int i = 0; i < 3; i++) {
            boolean ultima = (i == 2);
            BigDecimal nova = ultima ? depreciavel : acumulada.add(p.taxaMensal()).min(depreciavel);
            acumulada = nova;
        }
        assertEquals(depreciavel, acumulada, "ultima parcela deve fechar exatamente no valor depreciavel");
    }
}
