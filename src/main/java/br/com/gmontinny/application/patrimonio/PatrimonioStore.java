package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.AjusteValorContabil;
import br.com.gmontinny.domain.patrimonio.Baixa;
import br.com.gmontinny.domain.patrimonio.BemAnexo;
import br.com.gmontinny.domain.patrimonio.BemImovel;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import br.com.gmontinny.domain.patrimonio.Ente;
import br.com.gmontinny.domain.patrimonio.InventarioAnual;
import br.com.gmontinny.domain.patrimonio.LancamentoDepreciacao;
import br.com.gmontinny.domain.patrimonio.ParametroDepreciacao;
import br.com.gmontinny.domain.patrimonio.TabelaDepreciacaoPadrao;
import br.com.gmontinny.domain.patrimonio.TermoResponsabilidade;
import br.com.gmontinny.domain.patrimonio.Transferencia;
import br.com.gmontinny.domain.patrimonio.UnidadeGestora;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface PatrimonioStore {

    Optional<BemPatrimonial> findBem(String id);
    List<BemPatrimonial> findAllBens();
    boolean existsBem(String id);
    boolean existsSerial(String serial);
    void saveBem(BemPatrimonial bem);
    void updateBem(BemPatrimonial bem, int expectedVersion);
    void deleteBem(String id, int expectedVersion);

    void saveTransferencia(Transferencia t);
    void updateTransferencia(Transferencia t, int expectedVersion);
    Optional<Transferencia> findTransferenciaById(Long id);
    List<Transferencia> findTransferenciasByBem(String bemId);
    List<Transferencia> findAllTransferencias();

    void saveBaixa(Baixa baixa);
    boolean existsBaixaByBem(String bemId);
    Optional<Baixa> findBaixaByBem(String bemId);
    List<Baixa> findAllBaixas();

    void saveParametroDepreciacao(ParametroDepreciacao p);
    void updateParametroDepreciacao(ParametroDepreciacao p, int expectedVersion);
    Optional<ParametroDepreciacao> findParametroDepreciacao(String bemId);
    List<ParametroDepreciacao> findAllParametrosDepreciacao();
    void saveLancamento(LancamentoDepreciacao l);
    boolean existsLancamento(String bemId, String competencia);
    List<LancamentoDepreciacao> findLancamentosByBem(String bemId);
    List<LancamentoDepreciacao> findLancamentosByUgCompetencia(Long ugId, String competencia);
    List<LancamentoDepreciacao> findAllLancamentosDepreciacao();

    List<BemPatrimonial> findBensByUg(Long ugId);
    List<Baixa> findBaixasByUg(Long ugId);

    // Fase 8 & Fase 17
    Ente saveEnte(Ente ente);
    Ente updateEnte(Ente ente, int expectedVersion);
    Optional<Ente> findEnte(Long id);
    Optional<Ente> findEnteByCodigoIbge(String codigoIbge);
    boolean existsEnteByCnpj(String cnpj);
    List<Ente> findAllEntes();

    UnidadeGestora saveUnidadeGestora(UnidadeGestora ug);
    UnidadeGestora updateUnidadeGestora(UnidadeGestora ug, int expectedVersion);
    Optional<UnidadeGestora> findUnidadeGestora(Long id);
    List<UnidadeGestora> findUnidadesGestorasByEnte(Long enteId);
    List<UnidadeGestora> findAllUnidadesGestoras();

    void saveTermoResponsabilidade(TermoResponsabilidade termo);
    void updateTermoResponsabilidade(TermoResponsabilidade termo, int expectedVersion);
    List<TermoResponsabilidade> findTermosByBem(String bemId);
    Optional<TermoResponsabilidade> findTermoVigenteByBem(String bemId);

    InventarioAnual saveInventario(InventarioAnual inv);
    void updateInventario(InventarioAnual inv, int expectedVersion);
    Optional<InventarioAnual> findInventario(Long id);
    Optional<InventarioAnual> findInventarioByUgExercicio(Long ugId, int exercicio);
    List<InventarioAnual> findAllInventarios();
    void saveItemInventario(InventarioAnual.ItemInventario item);
    List<InventarioAnual.ItemInventario> findItensByInventario(Long inventarioId);

    // Fase 14 — Mídia e Anexos
    void updateBemImagem(String bemId, String imagemKey);
    BemAnexo saveAnexo(BemAnexo anexo);
    Optional<BemAnexo> findAnexo(Long anexoId);
    List<BemAnexo> findAnexosByBem(String bemId);
    void deleteAnexo(Long anexoId, int expectedVersion);
    boolean existsAnexoByBemAndTipo(String bemId, BemAnexo.TipoAnexo tipo);

    // Fase 15 — Tabela de Depreciação Padrão, Ajustes de Valor Contábil, Bens Imóveis e PostGIS
    TabelaDepreciacaoPadrao saveTabelaDepreciacao(TabelaDepreciacaoPadrao t);
    TabelaDepreciacaoPadrao updateTabelaDepreciacao(TabelaDepreciacaoPadrao t, int expectedVersion);
    Optional<TabelaDepreciacaoPadrao> findTabelaDepreciacao(Long enteId, String contaPcasp);
    List<TabelaDepreciacaoPadrao> findAllTabelasDepreciacao(Long enteId);

    AjusteValorContabil saveAjusteValor(AjusteValorContabil ajuste);
    List<AjusteValorContabil> findAjustesByBem(String bemId);
    List<AjusteValorContabil> findAllAjustesValor();

    BemImovel saveImovel(BemImovel imovel);
    BemImovel updateImovel(BemImovel imovel, int expectedVersion);
    Optional<BemImovel> findImovel(String bemId);
    List<BemImovel> findAllImoveis();
    BemImovel updateImovelGeometria(String bemId, String geoJson);
    List<SobreposicaoImovel> findSobreposicoesImovel(String bemId);
    void updateBemDepreciavel(String bemId, boolean depreciavel);

    List<BemProximo> findBensProximos(double lat, double lon, double raioMetros);

    record SobreposicaoImovel(String bemIdSobreposto, String matriculaCartorio, String enderecoCompleto, BigDecimal areaIntersecaoM2) {}
    record BemProximo(BemPatrimonial bem, double distanciaMetros) {}
}
