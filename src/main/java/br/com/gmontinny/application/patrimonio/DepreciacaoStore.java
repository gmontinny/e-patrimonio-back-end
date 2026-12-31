package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.AjusteValorContabil;
import br.com.gmontinny.domain.patrimonio.LancamentoDepreciacao;
import br.com.gmontinny.domain.patrimonio.ParametroDepreciacao;
import br.com.gmontinny.domain.patrimonio.TabelaDepreciacaoPadrao;

import java.util.List;
import java.util.Optional;

/**
 * Porta de persistência do subdomínio Contábil (Depreciação, Tabela Padrão e Ajustes de Valor NBC TSP 07).
 */
public interface DepreciacaoStore {

    void saveParametroDepreciacao(ParametroDepreciacao p);
    void updateParametroDepreciacao(ParametroDepreciacao p, int expectedVersion);
    Optional<ParametroDepreciacao> findParametroDepreciacao(String bemId);
    List<ParametroDepreciacao> findAllParametrosDepreciacao();

    void saveLancamento(LancamentoDepreciacao l);
    boolean existsLancamento(String bemId, String competencia);
    List<LancamentoDepreciacao> findLancamentosByBem(String bemId);
    List<LancamentoDepreciacao> findLancamentosByUgCompetencia(Long ugId, String competencia);
    List<LancamentoDepreciacao> findAllLancamentosDepreciacao();

    TabelaDepreciacaoPadrao saveTabelaDepreciacao(TabelaDepreciacaoPadrao t);
    TabelaDepreciacaoPadrao updateTabelaDepreciacao(TabelaDepreciacaoPadrao t, int expectedVersion);
    Optional<TabelaDepreciacaoPadrao> findTabelaDepreciacao(Long enteId, String contaPcasp);
    List<TabelaDepreciacaoPadrao> findAllTabelasDepreciacao(Long enteId);

    AjusteValorContabil saveAjusteValor(AjusteValorContabil ajuste);
    List<AjusteValorContabil> findAjustesByBem(String bemId);
    List<AjusteValorContabil> findAllAjustesValor();
}
