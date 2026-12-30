package br.com.gmontinny.it;

import br.com.gmontinny.application.patrimonio.BemImovelService;
import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.BemImovel;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.*;

class BemImovelPostGisIT extends AbstractIntegrationTest {

    @Autowired
    PatrimonioService patrimonioService;

    @Autowired
    BemImovelService imovelService;

    @Test
    @DisplayName("PostGIS MultiPolygon: ST_Area geodésica, detecção de sobreposição ST_Intersects, terreno não depreciável e ST_DWithin")
    void postGisMultiPolygonSobreposicaoEProximidade() {
        // 1. Cadastra dois bens patrimoniais com coordenadas pontuais em Cuiabá-MT (grava geom Point)
        patrimonioService.cadastrarBemCompleto("IMV-PG-01", "SN-IMV-01", BemPatrimonial.Situacao.ATIVO,
                "Terreno Centro Político", null, materialId, modeloId, fornecedorId, localId,
                new CoordenadaGeografica(-15.5692, -56.0731),
                null, "1.2.3.2.1.01.01", BemPatrimonial.TipoIncorporacao.COMPRA,
                null, null, null, null, BemPatrimonial.EstadoConservacao.BOM, null, true);

        patrimonioService.cadastrarBemCompleto("IMV-PG-02", "SN-IMV-02", BemPatrimonial.Situacao.ATIVO,
                "Terreno Vizinho Sobreposto", null, materialId, modeloId, fornecedorId, localId,
                new CoordenadaGeografica(-15.5695, -56.0735),
                null, "1.2.3.2.1.01.01", BemPatrimonial.TipoIncorporacao.COMPRA,
                null, null, null, null, BemPatrimonial.EstadoConservacao.BOM, null, true);

        // Polígono A (Cuiabá-MT)
        String polyA = """
                {"type":"Polygon","coordinates":[[[-56.0750,-15.5700],[-56.0730,-15.5700],[-56.0730,-15.5680],[-56.0750,-15.5680],[-56.0750,-15.5700]]]}
                """;
        // Polígono B parcialmente sobreposto ao Polígono A
        String polyB = """
                {"type":"Polygon","coordinates":[[[-56.0740,-15.5695],[-56.0720,-15.5695],[-56.0720,-15.5675],[-56.0740,-15.5675],[-56.0740,-15.5695]]]}
                """;

        BemImovel imovelA = imovelService.cadastrar("IMV-PG-01", BemImovel.TipoImovel.TERRENO,
                "MAT-1001", "1º Ofício Cuiabá", "Cuiabá/MT", "01.01.001", null, null,
                BemImovel.SituacaoFundiaria.REGULARIZADO, "Av. CPA, Lote 1, Cuiabá-MT", "5103403",
                new BigDecimal("47000.00"), null, polyA);

        BemImovel imovelB = imovelService.cadastrar("IMV-PG-02", BemImovel.TipoImovel.TERRENO,
                "MAT-1002", "1º Ofício Cuiabá", "Cuiabá/MT", "01.01.002", null, null,
                BemImovel.SituacaoFundiaria.EM_REGULARIZACAO, "Av. CPA, Lote 2, Cuiabá-MT", "5103403",
                new BigDecimal("47000.00"), null, polyB);

        // Regra contábil automática NBC TSP 07: TERRENO => depreciavel=false
        assertFalse(patrimonioService.findBem("IMV-PG-01").isDepreciavel());
        assertThrows(IllegalStateException.class,
                () -> patrimonioService.apurarDepreciacao("IMV-PG-01", YearMonth.of(2026, 1)));

        // Área geodésica calculada pelo PostGIS via ST_Area(geom::geography)
        assertNotNull(imovelA.getAreaGeodesicaM2());
        assertTrue(imovelA.getAreaGeodesicaM2().compareTo(new BigDecimal("10000")) > 0,
                "Área geodésica deve ser positiva (~47.000 m²), obtido: " + imovelA.getAreaGeodesicaM2());
        assertNotNull(imovelB.getAreaGeodesicaM2());

        // Detecção real de sobreposição via PostGIS ST_Intersects / ST_Intersection
        var sobreposicoes = imovelService.detectarSobreposicoes("IMV-PG-01");
        assertEquals(1, sobreposicoes.size(), "Deve detectar 1 imóvel sobreposto");
        assertEquals("IMV-PG-02", sobreposicoes.get(0).bemIdSobreposto());
        assertTrue(sobreposicoes.get(0).areaIntersecaoM2().compareTo(BigDecimal.ZERO) > 0,
                "Área de interseção deve ser > 0 m²");

        // Busca espacial por raio (ST_DWithin em bem_patrimonial.geom)
        var proximos = patrimonioService.buscarBensProximos(-15.5692, -56.0731, 500.0);
        assertTrue(proximos.size() >= 2, "Deve encontrar os 2 bens dentro do raio de 500m");
    }
}
