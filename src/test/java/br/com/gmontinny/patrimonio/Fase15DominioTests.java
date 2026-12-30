package br.com.gmontinny.patrimonio;

import br.com.gmontinny.application.patrimonio.GeoJsonPolygonValidator;
import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.application.patrimonio.PatrimonioStore;
import br.com.gmontinny.domain.patrimonio.AjusteValorContabil;
import br.com.gmontinny.domain.patrimonio.BemImovel;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class Fase15DominioTests {

    @Test
    @DisplayName("apurarDepreciacao bloqueia bem com depreciavel=false (NBC TSP 07)")
    void bloqueiaDepreciacaoDeBemNaoDepreciavel() {
        var store = mock(PatrimonioStore.class);
        var bemTerreno = new BemPatrimonial("IMV-TERR-1", 0, null, BemPatrimonial.Situacao.ATIVO,
                false, null, null, 1L, 1L, 1L, 1L, null,
                1L, "1.2.3.2.1.01.01", BemPatrimonial.TipoIncorporacao.COMPRA,
                LocalDate.of(2026, 1, 1), null, null, null,
                BemPatrimonial.EstadoConservacao.BOM, false);
        when(store.findBem("IMV-TERR-1")).thenReturn(Optional.of(bemTerreno));

        var service = new PatrimonioService(store);
        assertThrows(IllegalStateException.class,
                () -> service.apurarDepreciacao("IMV-TERR-1", YearMonth.of(2026, 2)));
    }

    @Test
    @DisplayName("AjusteValorContabil valida direção de IMPAIRMENT e REVERSAO_IMPAIRMENT")
    void validaRegrasAjusteValorContabil() {
        // IMPAIRMENT com valor >= anterior deve falhar
        assertThrows(IllegalArgumentException.class, () -> new AjusteValorContabil(
                "PAT-1", AjusteValorContabil.Tipo.IMPAIRMENT, LocalDate.of(2026, 3, 1),
                new BigDecimal("1000.00"), new BigDecimal("1000.00"),
                null, null, "PROC-1", "Laudo 1", "Eng. A", "user-1", Instant.now()));
        assertThrows(IllegalArgumentException.class, () -> new AjusteValorContabil(
                "PAT-1", AjusteValorContabil.Tipo.IMPAIRMENT, LocalDate.of(2026, 3, 1),
                new BigDecimal("1000.00"), new BigDecimal("1200.00"),
                null, null, "PROC-1", "Laudo 1", "Eng. A", "user-1", Instant.now()));

        // REVERSAO_IMPAIRMENT com valor <= anterior deve falhar
        assertThrows(IllegalArgumentException.class, () -> new AjusteValorContabil(
                "PAT-1", AjusteValorContabil.Tipo.REVERSAO_IMPAIRMENT, LocalDate.of(2026, 4, 1),
                new BigDecimal("800.00"), new BigDecimal("700.00"),
                null, null, "PROC-2", "Laudo 2", "Eng. A", "user-1", Instant.now()));

        // IMPAIRMENT válido calcula diferença negativa
        var imp = new AjusteValorContabil(
                "PAT-1", AjusteValorContabil.Tipo.IMPAIRMENT, LocalDate.of(2026, 3, 1),
                new BigDecimal("1000.00"), new BigDecimal("750.00"),
                null, null, "PROC-1", "Laudo 1", "Eng. A", "user-1", Instant.now());
        assertEquals(new BigDecimal("-250.00"), imp.getDiferenca());
    }

    @Test
    @DisplayName("Regra NBC TSP 07: terrenos, glebas e áreas institucionais não depreciam; edificações depreciam")
    void regraDepreciacaoPorTipoImovel() {
        assertFalse(BemImovel.TipoImovel.TERRENO.depreciavelPorPadrao());
        assertFalse(BemImovel.TipoImovel.GLEBA.depreciavelPorPadrao());
        assertFalse(BemImovel.TipoImovel.AREA_INSTITUCIONAL.depreciavelPorPadrao());
        assertTrue(BemImovel.TipoImovel.EDIFICACAO.depreciavelPorPadrao());
        assertTrue(BemImovel.TipoImovel.SALA_COMERCIAL.depreciavelPorPadrao());
    }

    @Test
    @DisplayName("GeoJsonPolygonValidator aceita Polygon/MultiPolygon válidos e rejeita inválidos")
    void validaGeometriaGeoJson() {
        String validPolygon = """
                {"type":"Polygon","coordinates":[[[-56.10,-15.60],[-56.09,-15.60],[-56.09,-15.59],[-56.10,-15.59],[-56.10,-15.60]]]}
                """;
        var mp = GeoJsonPolygonValidator.validarENormalizar(validPolygon);
        assertTrue(mp.isValid());
        assertEquals(1, mp.getNumGeometries());

        // Autointerseção (bowtie)
        String bowtie = """
                {"type":"Polygon","coordinates":[[[-56.10,-15.60],[-56.09,-15.59],[-56.09,-15.60],[-56.10,-15.59],[-56.10,-15.60]]]}
                """;
        assertThrows(IllegalArgumentException.class, () -> GeoJsonPolygonValidator.validarENormalizar(bowtie));

        // Anel aberto
        String openRing = """
                {"type":"Polygon","coordinates":[[[-56.10,-15.60],[-56.09,-15.60],[-56.09,-15.59],[-56.10,-15.59]]]}
                """;
        assertThrows(IllegalArgumentException.class, () -> GeoJsonPolygonValidator.validarENormalizar(openRing));

        // Tipo Point não permitido
        String point = """
                {"type":"Point","coordinates":[-56.10,-15.60]}
                """;
        assertThrows(IllegalArgumentException.class, () -> GeoJsonPolygonValidator.validarENormalizar(point));
    }
}
