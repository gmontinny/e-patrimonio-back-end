package br.com.gmontinny.application.patrimonio;

import br.com.gmontinny.domain.patrimonio.BemImovel;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
public class BemImovelService {

    private final PatrimonioStore store;

    public BemImovelService(PatrimonioStore store) {
        this.store = store;
    }

    @Auditable(operacao = "CRIAR_IMOVEL", recurso = "bem_patrimonial")
    public BemImovel cadastrar(String bemId, BemImovel.TipoImovel tipoImovel,
                               String matriculaCartorio, String cartorioRegistro, String comarca,
                               String inscricaoImobiliaria, String codigoCar, String codigoSigef,
                               BemImovel.SituacaoFundiaria situacaoFundiaria, String enderecoCompleto,
                               String municipioIbge, BigDecimal areaTerrenoM2,
                               BigDecimal areaConstruidaM2, String geometriaGeoJson) {
        store.findBem(bemId).orElseThrow(PatrimonioService.BemNaoEncontrado::new);
        if (store.findImovel(bemId).isPresent()) {
            throw new PatrimonioService.BemJaCadastrado("imóvel já cadastrado para o bem " + bemId);
        }

        String normalizedGeoJson = null;
        if (geometriaGeoJson != null && !geometriaGeoJson.isBlank()) {
            GeoJsonPolygonValidator.validarENormalizar(geometriaGeoJson);
            normalizedGeoJson = GeoJsonPolygonValidator.extrairGeometryJson(geometriaGeoJson);
        }

        // Regra contábil automática NBC TSP 07: terrenos/glebas/áreas institucionais não depreciam
        store.updateBemDepreciavel(bemId, tipoImovel.depreciavelPorPadrao());

        var imovel = new BemImovel(bemId, 0, tipoImovel,
                matriculaCartorio, cartorioRegistro, comarca,
                inscricaoImobiliaria, codigoCar, codigoSigef,
                situacaoFundiaria, enderecoCompleto, municipioIbge,
                areaTerrenoM2, areaConstruidaM2, null, normalizedGeoJson);
        return store.saveImovel(imovel);
    }

    @Auditable(operacao = "ALTERAR_IMOVEL", recurso = "bem_patrimonial")
    public BemImovel atualizar(String bemId, BemImovel.TipoImovel tipoImovel,
                               String matriculaCartorio, String cartorioRegistro, String comarca,
                               String inscricaoImobiliaria, String codigoCar, String codigoSigef,
                               BemImovel.SituacaoFundiaria situacaoFundiaria, String enderecoCompleto,
                               String municipioIbge, BigDecimal areaTerrenoM2,
                               BigDecimal areaConstruidaM2, String geometriaGeoJson, int expectedVersion) {
        var atual = store.findImovel(bemId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("imóvel não encontrado: " + bemId));

        String normalizedGeoJson = atual.getGeometriaGeoJson();
        if (geometriaGeoJson != null && !geometriaGeoJson.isBlank()) {
            GeoJsonPolygonValidator.validarENormalizar(geometriaGeoJson);
            normalizedGeoJson = GeoJsonPolygonValidator.extrairGeometryJson(geometriaGeoJson);
        }

        if (atual.getTipoImovel() != tipoImovel) {
            store.updateBemDepreciavel(bemId, tipoImovel.depreciavelPorPadrao());
        }

        var atualizado = new BemImovel(bemId, atual.getVersion(), tipoImovel,
                matriculaCartorio, cartorioRegistro, comarca,
                inscricaoImobiliaria, codigoCar, codigoSigef,
                situacaoFundiaria, enderecoCompleto, municipioIbge,
                areaTerrenoM2, areaConstruidaM2, atual.getAreaGeodesicaM2(), normalizedGeoJson);
        return store.updateImovel(atualizado, expectedVersion);
    }

    @Auditable(operacao = "ATUALIZAR_GEOMETRIA_IMOVEL", recurso = "bem_patrimonial")
    public BemImovel atualizarGeometria(String bemId, String geoJson) {
        store.findImovel(bemId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("imóvel não encontrado: " + bemId));
        GeoJsonPolygonValidator.validarENormalizar(geoJson);
        String normalized = GeoJsonPolygonValidator.extrairGeometryJson(geoJson);
        return store.updateImovelGeometria(bemId, normalized);
    }

    public BemImovel buscar(String bemId) {
        return store.findImovel(bemId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("imóvel não encontrado: " + bemId));
    }

    public List<BemImovel> listar() {
        return store.findAllImoveis();
    }

    public List<PatrimonioStore.SobreposicaoImovel> detectarSobreposicoes(String bemId) {
        store.findImovel(bemId)
                .orElseThrow(() -> new PatrimonioService.RecursoNaoEncontrado("imóvel não encontrado: " + bemId));
        return store.findSobreposicoesImovel(bemId);
    }
}
