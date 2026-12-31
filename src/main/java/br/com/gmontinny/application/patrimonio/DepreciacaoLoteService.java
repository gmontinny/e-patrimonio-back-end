package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.application.catalogo.CatalogoStore;
import br.com.gmontinny.domain.catalogo.Local;
import br.com.gmontinny.domain.catalogo.Setor;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.domain.patrimonio.LancamentoDepreciacao;
import br.com.gmontinny.domain.patrimonio.TabelaDepreciacaoPadrao;
import br.com.gmontinny.domain.patrimonio.UnidadeGestora;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class DepreciacaoLoteService {

    private static final Logger log = LoggerFactory.getLogger(DepreciacaoLoteService.class);
    private static final String LOCK_PREFIX = "lock:depreciacao:lote:";
    private static final Duration LOCK_TTL = Duration.ofSeconds(1800);

    private final PatrimonioStore patrimonioStore;
    private final CatalogoStore catalogoStore;
    private final DepreciacaoService depreciacaoService;
    private final RedisTemplate<String, String> redis;
    private final boolean scheduledEnabled;

    public DepreciacaoLoteService(PatrimonioStore patrimonioStore,
                                  CatalogoStore catalogoStore,
                                  DepreciacaoService depreciacaoService,
                                  RedisTemplate<String, String> redis,
                                  @Value("${depreciacao.lote.enabled:false}") boolean scheduledEnabled) {
        this.patrimonioStore = patrimonioStore;
        this.catalogoStore = catalogoStore;
        this.depreciacaoService = depreciacaoService;
        this.redis = redis;
        this.scheduledEnabled = scheduledEnabled;
    }

    // =========================================================================
    // Tabela de Depreciação Padrão (Ente + Conta PCASP)
    // =========================================================================

    @Auditable(operacao = "CONFIGURAR_TABELA_DEPRECIACAO", recurso = "patrimonio")
    public TabelaDepreciacaoPadrao salvarTabelaPadrao(Long enteId, String contaPcasp,
                                                      int vidaUtilMeses, BigDecimal percentualResidual,
                                                      boolean depreciavel) {
        patrimonioStore.findEnte(enteId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("ente não encontrado: " + enteId));
        var existing = patrimonioStore.findTabelaDepreciacao(enteId, contaPcasp.trim());
        if (existing.isPresent()) {
            var cur = existing.get();
            var updated = new TabelaDepreciacaoPadrao(cur.getId(), cur.getVersion(),
                    enteId, contaPcasp, vidaUtilMeses, percentualResidual, depreciavel);
            return patrimonioStore.updateTabelaDepreciacao(updated, cur.getVersion());
        }
        return patrimonioStore.saveTabelaDepreciacao(
                new TabelaDepreciacaoPadrao(enteId, contaPcasp, vidaUtilMeses, percentualResidual, depreciavel));
    }

    public List<TabelaDepreciacaoPadrao> listarTabelasPadrao(Long enteId) {
        return patrimonioStore.findAllTabelasDepreciacao(enteId);
    }

    /**
     * Aplica automaticamente parâmetros padrão (vida útil + residual) a um bem a partir da
     * tabela padrão cadastrada para {@code Ente + contaPcasp} quando o valor de aquisição é informado.
     */
    public Optional<TabelaDepreciacaoPadrao> buscarPadraoParaBem(BemPatrimonial bem) {
        if (bem.getUnidadeGestoraId() == null || bem.getContaPcasp() == null || bem.getContaPcasp().isBlank()) {
            return Optional.empty();
        }
        return patrimonioStore.findUnidadeGestora(bem.getUnidadeGestoraId())
                .flatMap(ug -> patrimonioStore.findTabelaDepreciacao(ug.getEnteId(), bem.getContaPcasp()));
    }

    public BigDecimal calcularValorResidualPadrao(BigDecimal valorAquisicao, TabelaDepreciacaoPadrao padrao) {
        return valorAquisicao.multiply(padrao.getPercentualResidual())
                .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
    }

    // =========================================================================
    // Apuração em Lote por UG + Trava Distribuída Redis
    // =========================================================================

    @Auditable(operacao = "APURAR_DEPRECIACAO_LOTE", recurso = "patrimonio")
    public ResumoLote apurarLote(Long unidadeGestoraId, YearMonth competencia, Long secretariaId) {
        if (unidadeGestoraId == null || unidadeGestoraId <= 0) {
            throw new IllegalArgumentException("unidadeGestoraId obrigatório");
        }
        if (competencia == null) {
            throw new IllegalArgumentException("competencia obrigatória (YYYY-MM)");
        }
        patrimonioStore.findUnidadeGestora(unidadeGestoraId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado(
                        "unidade gestora não encontrada: " + unidadeGestoraId));

        String lockKey = LOCK_PREFIX + unidadeGestoraId + ":" + competencia;
        String lockToken = UUID.randomUUID().toString();
        boolean lockAcquired = adquirirLockRedis(lockKey, lockToken);
        if (!lockAcquired) {
            throw new IllegalStateException(
                    "Apuração em lote já está em andamento para a UG " + unidadeGestoraId
                    + " na competência " + competencia + ".");
        }

        try {
            List<BemPatrimonial> bens = patrimonioStore.findBensByUg(unidadeGestoraId);
            if (secretariaId != null) {
                Map<Long, Local> locais = catalogoStore.findAllLocais().stream()
                        .collect(Collectors.toMap(Local::getId, Function.identity(), (a, b) -> a));
                Map<Long, Setor> setores = catalogoStore.findAllSetores().stream()
                        .collect(Collectors.toMap(Setor::getId, Function.identity(), (a, b) -> a));
                bens = bens.stream().filter(b -> {
                    Local l = locais.get(b.getLocalId());
                    Setor s = l != null ? setores.get(l.getSetorId()) : null;
                    return s != null && secretariaId.equals(s.getSecretariaId());
                }).toList();
            }

            int totalElegiveis = 0;
            int apurados = 0;
            int jaApurados = 0;
            int ignoradosNaoDepreciaveis = 0;
            int ignoradosBaixados = 0;
            int semParametro = 0;
            BigDecimal valorTotalDepreciado = BigDecimal.ZERO;

            for (BemPatrimonial bem : bens) {
                if (bem.isStatusBaixa()) {
                    ignoradosBaixados++;
                    continue;
                }
                if (!bem.isDepreciavel()) {
                    ignoradosNaoDepreciaveis++;
                    continue;
                }
                if (patrimonioStore.findParametroDepreciacao(bem.getId()).isEmpty()) {
                    semParametro++;
                    continue;
                }

                totalElegiveis++;
                try {
                    LancamentoDepreciacao lanc = depreciacaoService.apurarDepreciacao(bem.getId(), competencia);
                    apurados++;
                    valorTotalDepreciado = valorTotalDepreciado.add(lanc.getValorDepreciadoPeriodo());
                } catch (PatrimonioService.BemJaCadastrado dup) {
                    jaApurados++;
                } catch (IllegalStateException | IllegalArgumentException skip) {
                    // Bem já totalmente depreciado ou competência anterior ao início da depreciação
                    log.debug("Bem '{}' ignorado na competência {}: {}", bem.getId(), competencia, skip.getMessage());
                }
            }

            return new ResumoLote(
                    unidadeGestoraId, competencia.toString(), secretariaId,
                    totalElegiveis, apurados, jaApurados,
                    ignoradosNaoDepreciaveis, ignoradosBaixados, semParametro,
                    valorTotalDepreciado);
        } finally {
            liberarLockRedis(lockKey, lockToken);
        }
    }

    @Scheduled(cron = "${depreciacao.lote.cron:0 0 2 1 * *}")
    public void executarJobMensalAgendado() {
        if (!scheduledEnabled) {
            return;
        }
        YearMonth competenciaAnterior = YearMonth.now().minusMonths(1);
        List<UnidadeGestora> ugs = patrimonioStore.findAllUnidadesGestoras();
        log.info("Iniciando job agendado de depreciação em lote para competência {} ({} UGs).",
                competenciaAnterior, ugs.size());
        for (UnidadeGestora ug : ugs) {
            try {
                ResumoLote resumo = apurarLote(ug.getId(), competenciaAnterior, null);
                log.info("UG {} ({}): apurados={}, jaApurados={}, valorTotal={}",
                        ug.getId(), competenciaAnterior, resumo.apurados(),
                        resumo.jaApurados(), resumo.valorTotalDepreciado());
            } catch (Exception e) {
                log.warn("Falha/lock ao apurar depreciação em lote da UG {} ({}): {}",
                        ug.getId(), competenciaAnterior, e.getMessage());
            }
        }
    }

    private boolean adquirirLockRedis(String lockKey, String token) {
        try {
            Boolean ok = redis.opsForValue().setIfAbsent(lockKey, token, LOCK_TTL);
            return Boolean.TRUE.equals(ok);
        } catch (Exception e) {
            // Fail-open quando Redis está indisponível (ambientes de teste/H2 sem Redis)
            log.warn("Redis indisponível ao adquirir trava '{}'; seguindo em modo fail-open: {}",
                    lockKey, e.getMessage());
            return true;
        }
    }

    private void liberarLockRedis(String lockKey, String token) {
        try {
            String current = redis.opsForValue().get(lockKey);
            if (token.equals(current)) {
                redis.delete(lockKey);
            }
        } catch (Exception ignored) {}
    }

    public record ResumoLote(
            Long unidadeGestoraId,
            String competencia,
            Long secretariaId,
            int totalElegiveis,
            int apurados,
            int jaApurados,
            int ignoradosNaoDepreciaveis,
            int ignoradosBaixados,
            int semParametro,
            BigDecimal valorTotalDepreciado) {}
}
