package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.BemAnexo;
import br.com.gmontinny.domain.patrimonio.BemImovel;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Porta de persistência do subdomínio de Bens Patrimoniais, Imóveis e Anexos.
 */
public interface BemStore {

    Optional<BemPatrimonial> findBem(String id);
    List<BemPatrimonial> findAllBens();
    PaginaBens findBensPaginado(FiltrosBem filtros, int page, int size, String sort);
    boolean existsBem(String id);
    boolean existsSerial(String serial);
    void saveBem(BemPatrimonial bem);
    void updateBem(BemPatrimonial bem, int expectedVersion);
    void deleteBem(String id, int expectedVersion);
    List<BemPatrimonial> findBensByUg(Long ugId);
    void updateBemImagem(String bemId, String imagemKey);
    void updateBemDepreciavel(String bemId, boolean depreciavel);
    List<BemProximo> findBensProximos(double lat, double lon, double raioMetros);

    // Anexos (Fase 14)
    BemAnexo saveAnexo(BemAnexo anexo);
    Optional<BemAnexo> findAnexo(Long anexoId);
    List<BemAnexo> findAnexosByBem(String bemId);
    void deleteAnexo(Long anexoId, int expectedVersion);
    boolean existsAnexoByBemAndTipo(String bemId, BemAnexo.TipoAnexo tipo);

    // Bens Imóveis + PostGIS MultiPolygon (Fase 15)
    BemImovel saveImovel(BemImovel imovel);
    BemImovel updateImovel(BemImovel imovel, int expectedVersion);
    Optional<BemImovel> findImovel(String bemId);
    List<BemImovel> findAllImoveis();
    BemImovel updateImovelGeometria(String bemId, String geoJson);
    List<SobreposicaoImovel> findSobreposicoesImovel(String bemId);

    record SobreposicaoImovel(String bemIdSobreposto, String matriculaCartorio, String enderecoCompleto, BigDecimal areaIntersecaoM2) {}
    record BemProximo(BemPatrimonial bem, double distanciaMetros) {}
    record FiltrosBem(Long unidadeGestoraId, Long localId, Long setorId, Long secretariaId,
                      String situacao, Boolean statusBaixa, String contaPcasp, String busca) {
        public FiltrosBem(Long unidadeGestoraId, Long localId, Long setorId, Long secretariaId,
                          String situacao, String contaPcasp, String busca) {
            this(unidadeGestoraId, localId, setorId, secretariaId, situacao, null, contaPcasp, busca);
        }
    }
    record PaginaBens(List<BemPatrimonial> itens, long totalElements) {}
}
