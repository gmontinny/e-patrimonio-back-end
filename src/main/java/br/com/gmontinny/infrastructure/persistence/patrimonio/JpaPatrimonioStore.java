package br.com.gmontinny.infrastructure.persistence.patrimonio;

import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.domain.patrimonio.*;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Fachada composta de persistência delegando integralmente para os 6 adaptadores JPA coesos por subdomínio:
 * {@link JpaBemStore}, {@link JpaMovimentacaoStore}, {@link JpaDepreciacaoStore},
 * {@link JpaEnteStore}, {@link JpaTermoStore} e {@link JpaInventarioStore}.
 */
@Repository
@Transactional
public class JpaPatrimonioStore implements PatrimonioStore {

    private final JpaBemStore bemStore;
    private final JpaMovimentacaoStore movimentacaoStore;
    private final JpaDepreciacaoStore depreciacaoStore;
    private final JpaEnteStore enteStore;
    private final JpaTermoStore termoStore;
    private final JpaInventarioStore inventarioStore;

    public JpaPatrimonioStore(JpaBemStore bemStore,
                              JpaMovimentacaoStore movimentacaoStore,
                              JpaDepreciacaoStore depreciacaoStore,
                              JpaEnteStore enteStore,
                              JpaTermoStore termoStore,
                              JpaInventarioStore inventarioStore) {
        this.bemStore = bemStore;
        this.movimentacaoStore = movimentacaoStore;
        this.depreciacaoStore = depreciacaoStore;
        this.enteStore = enteStore;
        this.termoStore = termoStore;
        this.inventarioStore = inventarioStore;
    }

    // --- BemStore ---
    @Override public Optional<BemPatrimonial> findBem(String id) { return bemStore.findBem(id); }
    @Override public List<BemPatrimonial> findAllBens() { return bemStore.findAllBens(); }
    @Override public PaginaBens findBensPaginado(FiltrosBem f, int page, int size, String sort) { return bemStore.findBensPaginado(f, page, size, sort); }
    @Override public boolean existsBem(String id) { return bemStore.existsBem(id); }
    @Override public boolean existsSerial(String serial) { return bemStore.existsSerial(serial); }
    @Override public void saveBem(BemPatrimonial bem) { bemStore.saveBem(bem); }
    @Override public void updateBem(BemPatrimonial bem, int expectedVersion) { bemStore.updateBem(bem, expectedVersion); }
    @Override public void deleteBem(String id, int expectedVersion) { bemStore.deleteBem(id, expectedVersion); }
    @Override public List<BemPatrimonial> findBensByUg(Long ugId) { return bemStore.findBensByUg(ugId); }
    @Override public void updateBemImagem(String bemId, String imagemKey) { bemStore.updateBemImagem(bemId, imagemKey); }
    @Override public void updateBemDepreciavel(String bemId, boolean depreciavel) { bemStore.updateBemDepreciavel(bemId, depreciavel); }
    @Override public List<BemProximo> findBensProximos(double lat, double lon, double raioMetros) { return bemStore.findBensProximos(lat, lon, raioMetros); }
    @Override public BemAnexo saveAnexo(BemAnexo anexo) { return bemStore.saveAnexo(anexo); }
    @Override public Optional<BemAnexo> findAnexo(Long anexoId) { return bemStore.findAnexo(anexoId); }
    @Override public List<BemAnexo> findAnexosByBem(String bemId) { return bemStore.findAnexosByBem(bemId); }
    @Override public void deleteAnexo(Long anexoId, int expectedVersion) { bemStore.deleteAnexo(anexoId, expectedVersion); }
    @Override public boolean existsAnexoByBemAndTipo(String bemId, BemAnexo.TipoAnexo tipo) { return bemStore.existsAnexoByBemAndTipo(bemId, tipo); }
    @Override public BemImovel saveImovel(BemImovel imovel) { return bemStore.saveImovel(imovel); }
    @Override public BemImovel updateImovel(BemImovel imovel, int expectedVersion) { return bemStore.updateImovel(imovel, expectedVersion); }
    @Override public Optional<BemImovel> findImovel(String bemId) { return bemStore.findImovel(bemId); }
    @Override public List<BemImovel> findAllImoveis() { return bemStore.findAllImoveis(); }
    @Override public BemImovel updateImovelGeometria(String bemId, String geoJson) { return bemStore.updateImovelGeometria(bemId, geoJson); }
    @Override public List<SobreposicaoImovel> findSobreposicoesImovel(String bemId) { return bemStore.findSobreposicoesImovel(bemId); }

    // --- MovimentacaoStore ---
    @Override public void saveTransferencia(Transferencia t) { movimentacaoStore.saveTransferencia(t); }
    @Override public void updateTransferencia(Transferencia t, int expectedVersion) { movimentacaoStore.updateTransferencia(t, expectedVersion); }
    @Override public Optional<Transferencia> findTransferenciaById(Long id) { return movimentacaoStore.findTransferenciaById(id); }
    @Override public List<Transferencia> findTransferenciasByBem(String bemId) { return movimentacaoStore.findTransferenciasByBem(bemId); }
    @Override public List<Transferencia> findAllTransferencias() { return movimentacaoStore.findAllTransferencias(); }
    @Override public void saveBaixa(Baixa baixa) { movimentacaoStore.saveBaixa(baixa); }
    @Override public boolean existsBaixaByBem(String bemId) { return movimentacaoStore.existsBaixaByBem(bemId); }
    @Override public Optional<Baixa> findBaixaByBem(String bemId) { return movimentacaoStore.findBaixaByBem(bemId); }
    @Override public List<Baixa> findAllBaixas() { return movimentacaoStore.findAllBaixas(); }
    @Override public List<Baixa> findBaixasByUg(Long ugId) { return movimentacaoStore.findBaixasByUg(ugId); }

    // --- DepreciacaoStore ---
    @Override public void saveParametroDepreciacao(ParametroDepreciacao p) { depreciacaoStore.saveParametroDepreciacao(p); }
    @Override public void updateParametroDepreciacao(ParametroDepreciacao p, int expectedVersion) { depreciacaoStore.updateParametroDepreciacao(p, expectedVersion); }
    @Override public Optional<ParametroDepreciacao> findParametroDepreciacao(String bemId) { return depreciacaoStore.findParametroDepreciacao(bemId); }
    @Override public List<ParametroDepreciacao> findAllParametrosDepreciacao() { return depreciacaoStore.findAllParametrosDepreciacao(); }
    @Override public void saveLancamento(LancamentoDepreciacao l) { depreciacaoStore.saveLancamento(l); }
    @Override public boolean existsLancamento(String bemId, String competencia) { return depreciacaoStore.existsLancamento(bemId, competencia); }
    @Override public List<LancamentoDepreciacao> findLancamentosByBem(String bemId) { return depreciacaoStore.findLancamentosByBem(bemId); }
    @Override public List<LancamentoDepreciacao> findLancamentosByUgCompetencia(Long ugId, String competencia) { return depreciacaoStore.findLancamentosByUgCompetencia(ugId, competencia); }
    @Override public List<LancamentoDepreciacao> findAllLancamentosDepreciacao() { return depreciacaoStore.findAllLancamentosDepreciacao(); }
    @Override public TabelaDepreciacaoPadrao saveTabelaDepreciacao(TabelaDepreciacaoPadrao t) { return depreciacaoStore.saveTabelaDepreciacao(t); }
    @Override public TabelaDepreciacaoPadrao updateTabelaDepreciacao(TabelaDepreciacaoPadrao t, int expectedVersion) { return depreciacaoStore.updateTabelaDepreciacao(t, expectedVersion); }
    @Override public Optional<TabelaDepreciacaoPadrao> findTabelaDepreciacao(Long enteId, String contaPcasp) { return depreciacaoStore.findTabelaDepreciacao(enteId, contaPcasp); }
    @Override public List<TabelaDepreciacaoPadrao> findAllTabelasDepreciacao(Long enteId) { return depreciacaoStore.findAllTabelasDepreciacao(enteId); }
    @Override public AjusteValorContabil saveAjusteValor(AjusteValorContabil ajuste) { return depreciacaoStore.saveAjusteValor(ajuste); }
    @Override public List<AjusteValorContabil> findAjustesByBem(String bemId) { return depreciacaoStore.findAjustesByBem(bemId); }
    @Override public List<AjusteValorContabil> findAllAjustesValor() { return depreciacaoStore.findAllAjustesValor(); }

    // --- EnteStore ---
    @Override public Ente saveEnte(Ente ente) { return enteStore.saveEnte(ente); }
    @Override public Ente updateEnte(Ente ente, int expectedVersion) { return enteStore.updateEnte(ente, expectedVersion); }
    @Override public Optional<Ente> findEnte(Long id) { return enteStore.findEnte(id); }
    @Override public Optional<Ente> findEnteByCodigoIbge(String codigoIbge) { return enteStore.findEnteByCodigoIbge(codigoIbge); }
    @Override public boolean existsEnteByCnpj(String cnpj) { return enteStore.existsEnteByCnpj(cnpj); }
    @Override public List<Ente> findAllEntes() { return enteStore.findAllEntes(); }
    @Override public UnidadeGestora saveUnidadeGestora(UnidadeGestora ug) { return enteStore.saveUnidadeGestora(ug); }
    @Override public UnidadeGestora updateUnidadeGestora(UnidadeGestora ug, int expectedVersion) { return enteStore.updateUnidadeGestora(ug, expectedVersion); }
    @Override public Optional<UnidadeGestora> findUnidadeGestora(Long id) { return enteStore.findUnidadeGestora(id); }
    @Override public List<UnidadeGestora> findUnidadesGestorasByEnte(Long enteId) { return enteStore.findUnidadesGestorasByEnte(enteId); }
    @Override public List<UnidadeGestora> findAllUnidadesGestoras() { return enteStore.findAllUnidadesGestoras(); }

    // --- TermoStore ---
    @Override public void saveTermoResponsabilidade(TermoResponsabilidade termo) { termoStore.saveTermoResponsabilidade(termo); }
    @Override public void updateTermoResponsabilidade(TermoResponsabilidade termo, int expectedVersion) { termoStore.updateTermoResponsabilidade(termo, expectedVersion); }
    @Override public List<TermoResponsabilidade> findTermosByBem(String bemId) { return termoStore.findTermosByBem(bemId); }
    @Override public Optional<TermoResponsabilidade> findTermoVigenteByBem(String bemId) { return termoStore.findTermoVigenteByBem(bemId); }

    // --- InventarioStore ---
    @Override public InventarioAnual saveInventario(InventarioAnual inv) { return inventarioStore.saveInventario(inv); }
    @Override public void updateInventario(InventarioAnual inv, int expectedVersion) { inventarioStore.updateInventario(inv, expectedVersion); }
    @Override public Optional<InventarioAnual> findInventario(Long id) { return inventarioStore.findInventario(id); }
    @Override public Optional<InventarioAnual> findInventarioByUgExercicio(Long ugId, int exercicio) { return inventarioStore.findInventarioByUgExercicio(ugId, exercicio); }
    @Override public List<InventarioAnual> findAllInventarios() { return inventarioStore.findAllInventarios(); }
    @Override public void saveItemInventario(InventarioAnual.ItemInventario item) { inventarioStore.saveItemInventario(item); }
    @Override public List<InventarioAnual.ItemInventario> findItensByInventario(Long inventarioId) { return inventarioStore.findItensByInventario(inventarioId); }
}
