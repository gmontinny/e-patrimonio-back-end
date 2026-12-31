package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.LancamentoDepreciacao;
import br.com.gmontinny.domain.patrimonio.ParametroDepreciacao;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * Serviço de aplicação coeso para Depreciação Contábil (NBC TSP 07):
 * parametrização, apuração mensal idempotente, histórico e simulação.
 */
@Service
public class DepreciacaoService {

    private final BemStore bemStore;
    private final DepreciacaoStore depreciacaoStore;

    public DepreciacaoService(BemStore bemStore, DepreciacaoStore depreciacaoStore) {
        this.bemStore = bemStore;
        this.depreciacaoStore = depreciacaoStore;
    }

    @Auditable(operacao = "CONFIGURAR_DEPRECIACAO", recurso = "bem_patrimonial")
    public ParametroDepreciacao configurarDepreciacao(String bemId, BigDecimal valorAquisicao,
                                                      BigDecimal valorResidual, int vidaUtilMeses,
                                                      YearMonth inicioDepreciacao) {
        var bem = bemStore.findBem(bemId).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        if (bem.isStatusBaixa()) throw new IllegalStateException("bem com baixa não pode ser configurado para depreciação");
        var param = new ParametroDepreciacao(bemId, valorAquisicao, valorResidual,
                vidaUtilMeses, inicioDepreciacao);
        depreciacaoStore.findParametroDepreciacao(bemId).ifPresentOrElse(
                existing -> depreciacaoStore.updateParametroDepreciacao(
                        new ParametroDepreciacao(existing.getId(), existing.getVersion(),
                                bemId, valorAquisicao, valorResidual, vidaUtilMeses, inicioDepreciacao),
                        existing.getVersion()),
                () -> depreciacaoStore.saveParametroDepreciacao(param));
        return param;
    }

    public ParametroDepreciacao findParametroDepreciacao(String bemId) {
        bemStore.findBem(bemId).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        return depreciacaoStore.findParametroDepreciacao(bemId).orElseThrow(() ->
                new PatrimonioService.RecursoNaoEncontrado("parâmetros de depreciação não configurados para este bem"));
    }

    @Auditable(operacao = "APURAR_DEPRECIACAO", recurso = "bem_patrimonial")
    public LancamentoDepreciacao apurarDepreciacao(String bemId, YearMonth competencia) {
        var bem = bemStore.findBem(bemId).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        if (bem.isStatusBaixa()) throw new IllegalStateException("bem com baixa não pode ser depreciado");
        if (!bem.isDepreciavel()) throw new IllegalStateException("bem marcado como não depreciável (NBC TSP 07)");
        var param = depreciacaoStore.findParametroDepreciacao(bemId).orElseThrow(() ->
                new PatrimonioService.RecursoNaoEncontrado("parâmetros de depreciação não configurados"));
        if (!competencia.isBefore(param.getInicioDepreciacao().plusMonths(param.getVidaUtilMeses())))
            throw new IllegalStateException("bem já totalmente depreciado");
        if (competencia.isBefore(param.getInicioDepreciacao()))
            throw new IllegalArgumentException("competência anterior ao início da depreciação");
        String competenciaStr = competencia.toString();
        if (depreciacaoStore.existsLancamento(bemId, competenciaStr))
            throw new PatrimonioService.BemJaCadastrado("depreciação já apurada para esta competência");
        var lancamentos = depreciacaoStore.findLancamentosByBem(bemId);
        BigDecimal acumuladaAnterior = lancamentos.stream()
                .filter(l -> !l.getCompetencia().isBefore(param.getInicioDepreciacao()))
                .map(LancamentoDepreciacao::getDepreciacaoAcumulada)
                .max(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);
        BigDecimal depreciavel = param.getValorAquisicao().subtract(param.getValorResidual());
        boolean ultimaParcela = !competencia.plusMonths(1)
                .isBefore(param.getInicioDepreciacao().plusMonths(param.getVidaUtilMeses()));
        BigDecimal novaAcumulada = ultimaParcela
                ? depreciavel
                : acumuladaAnterior.add(param.taxaMensal()).min(depreciavel);
        BigDecimal periodo = novaAcumulada.subtract(acumuladaAnterior);
        var lancamento = new LancamentoDepreciacao(bemId, competencia, periodo,
                novaAcumulada, param.getValorResidual(), param.getValorAquisicao());
        depreciacaoStore.saveLancamento(lancamento);
        return lancamento;
    }

    public List<LancamentoDepreciacao> historicoDepreciacao(String bemId) {
        bemStore.findBem(bemId).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        return depreciacaoStore.findLancamentosByBem(bemId);
    }

    public List<LancamentoDepreciacao> simularDepreciacao(String bemId) {
        bemStore.findBem(bemId).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        var param = depreciacaoStore.findParametroDepreciacao(bemId).orElseThrow(() ->
                new PatrimonioService.RecursoNaoEncontrado("parâmetros de depreciação não configurados"));
        List<LancamentoDepreciacao> simulacao = new ArrayList<>();
        BigDecimal acumulada = BigDecimal.ZERO;
        BigDecimal depreciavel = param.getValorAquisicao().subtract(param.getValorResidual());
        int meses = param.getVidaUtilMeses();
        for (int i = 0; i < meses; i++) {
            YearMonth comp = param.getInicioDepreciacao().plusMonths(i);
            boolean ultima = (i == meses - 1);
            BigDecimal novaAcumulada = ultima
                    ? depreciavel
                    : acumulada.add(param.taxaMensal()).min(depreciavel);
            BigDecimal periodo = novaAcumulada.subtract(acumulada);
            simulacao.add(new LancamentoDepreciacao(bemId, comp, periodo,
                    novaAcumulada, param.getValorResidual(), param.getValorAquisicao()));
            acumulada = novaAcumulada;
            if (acumulada.compareTo(depreciavel) >= 0) break;
        }
        return simulacao;
    }
}
