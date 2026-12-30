package br.com.gmontinny.it;

import br.com.gmontinny.application.patrimonio.DepreciacaoLoteService;
import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.domain.patrimonio.Ente;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.*;

class DepreciacaoLoteIT extends AbstractIntegrationTest {

    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4")
            .withExposedPorts(6379)
            .waitingFor(Wait.forListeningPort().withStartupTimeout(Duration.ofSeconds(30)));

    static {
        REDIS.start();
    }

    @DynamicPropertySource
    static void registerRedis(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Autowired
    PatrimonioService patrimonioService;

    @Autowired
    DepreciacaoLoteService loteService;

    @Autowired
    RedisTemplate<String, String> redis;

    @Test
    @DisplayName("Apuração em lote por UG com tabela padrão, idempotência e trava distribuída Redis real")
    void apuracaoEmLoteComIdempotenciaETravaRedis() {
        var ente = patrimonioService.criarEnte("Estado MT Lote", "MT", "5103403",
                Ente.Esfera.ESTADUAL, "03.507.415/0001-44");
        var ug = patrimonioService.criarUnidadeGestora(ente.getId(), "UG-LOTE-01", "SEPLAG Lote");

        // 1. Cadastra parâmetro padrão por Ente + PCASP
        var padrao = loteService.salvarTabelaPadrao(
                ente.getId(), "1.2.3.1.1.01.02", 60, new BigDecimal("10.00"), true);
        assertEquals(60, padrao.getVidaUtilMeses());
        assertEquals(new BigDecimal("1000.00"),
                loteService.calcularValorResidualPadrao(new BigDecimal("10000.00"), padrao));

        // 2. Bem elegível (depreciável + parâmetro configurado)
        patrimonioService.cadastrarBemCompleto("LOTE-01", "SN-LOTE-01", BemPatrimonial.Situacao.ATIVO,
                null, null, materialId, modeloId, fornecedorId, localId, null,
                ug.getId(), "1.2.3.1.1.01.02", BemPatrimonial.TipoIncorporacao.COMPRA,
                LocalDate.of(2026, 1, 1), null, null, null,
                BemPatrimonial.EstadoConservacao.BOM, null, true);
        patrimonioService.configurarDepreciacao("LOTE-01",
                new BigDecimal("12000.00"), new BigDecimal("2000.00"), 10, YearMonth.of(2026, 1));

        // 3. Bem não depreciável (terreno)
        patrimonioService.cadastrarBemCompleto("LOTE-02", "SN-LOTE-02", BemPatrimonial.Situacao.ATIVO,
                null, null, materialId, modeloId, fornecedorId, localId, null,
                ug.getId(), "1.2.3.2.1.01.01", BemPatrimonial.TipoIncorporacao.COMPRA,
                LocalDate.of(2026, 1, 1), null, null, null,
                BemPatrimonial.EstadoConservacao.BOM, null, false);

        // 4. Bem baixado
        patrimonioService.cadastrarBemCompleto("LOTE-03", "SN-LOTE-03", BemPatrimonial.Situacao.ATIVO,
                null, null, materialId, modeloId, fornecedorId, localId, null,
                ug.getId(), "1.2.3.1.1.01.02", BemPatrimonial.TipoIncorporacao.COMPRA,
                LocalDate.of(2026, 1, 1), null, null, null,
                BemPatrimonial.EstadoConservacao.BOM, null, true);
        patrimonioService.baixarBem("LOTE-03", "user-lote-uuid");

        // 5. Bem sem parâmetro
        patrimonioService.cadastrarBemCompleto("LOTE-04", "SN-LOTE-04", BemPatrimonial.Situacao.ATIVO,
                null, null, materialId, modeloId, fornecedorId, localId, null,
                ug.getId(), "1.2.3.1.1.01.02", BemPatrimonial.TipoIncorporacao.COMPRA,
                LocalDate.of(2026, 1, 1), null, null, null,
                BemPatrimonial.EstadoConservacao.BOM, null, true);

        // Primeira execução
        var r1 = loteService.apurarLote(ug.getId(), YearMonth.of(2026, 1), null);
        assertEquals(1, r1.totalElegiveis());
        assertEquals(1, r1.apurados());
        assertEquals(0, r1.jaApurados());
        assertEquals(1, r1.ignoradosNaoDepreciaveis());
        assertEquals(1, r1.ignoradosBaixados());
        assertEquals(1, r1.semParametro());
        assertEquals(0, new BigDecimal("1000.00").compareTo(r1.valorTotalDepreciado()));

        // Segunda execução (idempotente)
        var r2 = loteService.apurarLote(ug.getId(), YearMonth.of(2026, 1), null);
        assertEquals(0, r2.apurados());
        assertEquals(1, r2.jaApurados());
        assertEquals(0, BigDecimal.ZERO.compareTo(r2.valorTotalDepreciado()));

        // Trava distribuída Redis bloqueia execução concorrente
        String lockKey = "lock:depreciacao:lote:" + ug.getId() + ":2026-02";
        redis.opsForValue().set(lockKey, "outra-replica", Duration.ofMinutes(5));
        try {
            assertThrows(IllegalStateException.class,
                    () -> loteService.apurarLote(ug.getId(), YearMonth.of(2026, 2), null));
        } finally {
            redis.delete(lockKey);
        }
    }
}
