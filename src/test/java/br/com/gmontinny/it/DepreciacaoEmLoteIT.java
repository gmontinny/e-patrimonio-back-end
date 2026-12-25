package br.com.gmontinny.it;

import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.domain.patrimonio.LancamentoDepreciacao;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Transactional
class DepreciacaoEmLoteIT extends AbstractIntegrationTest {

    @Autowired
    PatrimonioService patrimonioService;

    private void cadastrarBem(String tombamento) {
        patrimonioService.cadastrarBem(tombamento, null,
                BemPatrimonial.Situacao.ATIVO, null, null,
                materialId, modeloId, fornecedorId, localId);
    }

    @Test
    void apuracaoIdempotentePorCompetencia() {
        cadastrarBem("PAT-IDEM-001");
        patrimonioService.configurarDepreciacao("PAT-IDEM-001",
                new BigDecimal("12000.00"), new BigDecimal("2000.00"),
                60, YearMonth.of(2025, 1));

        var l1 = patrimonioService.apurarDepreciacao("PAT-IDEM-001", YearMonth.of(2025, 1));
        assertNotNull(l1);
        assertEquals(new BigDecimal("166.67"), l1.getValorDepreciadoPeriodo());

        assertThrows(PatrimonioService.BemJaCadastrado.class, () ->
                patrimonioService.apurarDepreciacao("PAT-IDEM-001", YearMonth.of(2025, 1)));
    }

    @Test
    void fechamentoExatoNaUltimaParcela() {
        cadastrarBem("PAT-FECH-001");
        // (1000 - 1) / 3 = 333.00 por mês; última parcela fecha em 999.00
        patrimonioService.configurarDepreciacao("PAT-FECH-001",
                new BigDecimal("1000.00"), new BigDecimal("1.00"),
                3, YearMonth.of(2025, 1));

        patrimonioService.apurarDepreciacao("PAT-FECH-001", YearMonth.of(2025, 1));
        patrimonioService.apurarDepreciacao("PAT-FECH-001", YearMonth.of(2025, 2));
        var ultima = patrimonioService.apurarDepreciacao("PAT-FECH-001", YearMonth.of(2025, 3));

        assertEquals(new BigDecimal("999.00"), ultima.getDepreciacaoAcumulada(),
                "última parcela deve fechar exatamente no valor depreciável");
        assertEquals(new BigDecimal("1.00"), ultima.getValorContabilLiquido(),
                "valor líquido deve ser igual ao residual na última parcela");
    }

    @Test
    void bemBaixadoNaoPodeSerDepreciado() {
        cadastrarBem("PAT-BAIXA-001");
        patrimonioService.configurarDepreciacao("PAT-BAIXA-001",
                new BigDecimal("5000.00"), new BigDecimal("500.00"),
                24, YearMonth.of(2025, 1));
        patrimonioService.baixarBem("PAT-BAIXA-001", "user-uuid-test");

        assertThrows(IllegalStateException.class, () ->
                patrimonioService.apurarDepreciacao("PAT-BAIXA-001", YearMonth.of(2025, 1)));
    }

    @Test
    void simulacaoRetornaTodasAsParcelas() {
        cadastrarBem("PAT-SIM-001");
        patrimonioService.configurarDepreciacao("PAT-SIM-001",
                new BigDecimal("12000.00"), new BigDecimal("2000.00"),
                60, YearMonth.of(2025, 1));

        List<LancamentoDepreciacao> simulacao = patrimonioService.simularDepreciacao("PAT-SIM-001");

        assertEquals(60, simulacao.size());
        var ultima = simulacao.getLast();
        assertEquals(new BigDecimal("10000.00"), ultima.getDepreciacaoAcumulada(),
                "acumulada final deve ser igual ao valor depreciável (12000 - 2000)");
        assertEquals(new BigDecimal("2000.00"), ultima.getValorContabilLiquido(),
                "valor líquido final deve ser igual ao residual");
    }
}
