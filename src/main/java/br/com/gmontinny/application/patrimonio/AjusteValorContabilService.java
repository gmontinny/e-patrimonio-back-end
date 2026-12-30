package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.AjusteValorContabil;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.domain.patrimonio.LancamentoDepreciacao;
import br.com.gmontinny.domain.patrimonio.ParametroDepreciacao;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;

/**
 * Gestão de Reavaliação, Impairment (redução ao valor recuperável) e Reversão de Impairment
 * com recálculo prospectivo de depreciação (NBC TSP 07 / NBC TSP 09).
 */
@Service
public class AjusteValorContabilService {

    private final PatrimonioStore store;

    public AjusteValorContabilService(PatrimonioStore store) {
        this.store = store;
    }

    @Auditable(operacao = "REGISTRAR_AJUSTE_VALOR", recurso = "bem_patrimonial")
    public AjusteValorContabil registrarAjuste(String bemId,
                                               AjusteValorContabil.Tipo tipo,
                                               LocalDate dataEvento,
                                               BigDecimal valorNovo,
                                               Integer novaVidaUtilMeses,
                                               BigDecimal novoValorResidual,
                                               String processoAdministrativo,
                                               String laudoAvaliacao,
                                               String responsavelTecnico,
                                               String usuarioId) {
        BemPatrimonial bem = store.findBem(bemId)
                .orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        if (bem.isStatusBaixa()) {
            throw new IllegalStateException("Bem baixado não pode sofrer reavaliação ou impairment.");
        }

        BigDecimal valorContabilAtual = calcularValorContabilAtual(bemId);

        var ajuste = new AjusteValorContabil(
                bemId, tipo, dataEvento, valorContabilAtual, valorNovo,
                novaVidaUtilMeses, novoValorResidual,
                processoAdministrativo, laudoAvaliacao, responsavelTecnico,
                usuarioId != null && !usuarioId.isBlank() ? usuarioId : "system",
                Instant.now());

        AjusteValorContabil salvo = store.saveAjusteValor(ajuste);

        // Recálculo prospectivo (NBC TSP 07): preserva 100% dos lançamentos passados
        // e atualiza os parâmetros de depreciação a partir da próxima competência livre.
        store.findParametroDepreciacao(bemId).ifPresent(param -> {
            List<LancamentoDepreciacao> historico = store.findLancamentosByBem(bemId);
            YearMonth competenciaEvento = YearMonth.from(dataEvento);
            YearMonth inicioProspectivo = competenciaEvento;
            while (store.existsLancamento(bemId, inicioProspectivo.toString())) {
                inicioProspectivo = inicioProspectivo.plusMonths(1);
            }

            long mesesJaDepreciadosNoCiclo = historico.stream()
                    .filter(l -> !l.getCompetencia().isBefore(param.getInicioDepreciacao()))
                    .count();
            int vidaRestante = Math.max(1, param.getVidaUtilMeses() - (int) mesesJaDepreciadosNoCiclo);
            int vidaAtualizada = (novaVidaUtilMeses != null) ? novaVidaUtilMeses : vidaRestante;
            BigDecimal residualAtualizado = (novoValorResidual != null)
                    ? novoValorResidual
                    : param.getValorResidual().min(valorNovo);

            var novoParam = new ParametroDepreciacao(
                    param.getId(), param.getVersion(), bemId,
                    valorNovo, residualAtualizado, vidaAtualizada, inicioProspectivo);
            store.updateParametroDepreciacao(novoParam, param.getVersion());
        });

        return salvo;
    }

    public List<AjusteValorContabil> listarAjustes(String bemId) {
        store.findBem(bemId).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        return store.findAjustesByBem(bemId);
    }

    public BigDecimal calcularValorContabilAtual(String bemId) {
        List<LancamentoDepreciacao> lancs = store.findLancamentosByBem(bemId);
        List<AjusteValorContabil> ajustes = store.findAjustesByBem(bemId);

        LancamentoDepreciacao ultimoLanc = lancs.stream()
                .max(Comparator.comparing(LancamentoDepreciacao::getCompetencia))
                .orElse(null);
        AjusteValorContabil ultimoAjuste = ajustes.stream()
                .max(Comparator.comparing(AjusteValorContabil::getDataEvento)
                        .thenComparing(a -> a.getId() != null ? a.getId() : 0L))
                .orElse(null);

        if (ultimoAjuste != null && (ultimoLanc == null
                || !YearMonth.from(ultimoAjuste.getDataEvento()).isBefore(ultimoLanc.getCompetencia()))) {
            return ultimoAjuste.getValorNovo();
        }
        if (ultimoLanc != null) {
            return ultimoLanc.getValorContabilLiquido();
        }
        return store.findParametroDepreciacao(bemId)
                .map(ParametroDepreciacao::getValorAquisicao)
                .orElse(BigDecimal.ZERO);
    }
}
