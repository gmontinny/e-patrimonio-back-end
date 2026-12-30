package br.com.gmontinny.domain.patrimonio;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Extensão 1:1 de {@link BemPatrimonial} para patrimônio imobiliário georreferenciado
 * (matrícula, cartório, CAR/SIGEF, situação fundiária e geometria MultiPolygon SRID 4326).
 */
public class BemImovel {

    public enum TipoImovel {
        TERRENO,
        EDIFICACAO,
        GLEBA,
        SALA_COMERCIAL,
        AREA_INSTITUCIONAL;

        private static final Set<TipoImovel> NAO_DEPRECIAVEIS = Set.of(
                TERRENO, GLEBA, AREA_INSTITUCIONAL);

        /** Regra contábil NBC TSP 07: terrenos, glebas e áreas institucionais não sofrem depreciação. */
        public boolean depreciavelPorPadrao() {
            return !NAO_DEPRECIAVEIS.contains(this);
        }
    }

    public enum SituacaoFundiaria {
        REGULARIZADO,
        EM_REGULARIZACAO,
        POSSE,
        CEDIDO,
        INVADIDO
    }

    private final String bemId;
    private final int version;
    private final TipoImovel tipoImovel;
    private final String matriculaCartorio;
    private final String cartorioRegistro;
    private final String comarca;
    private final String inscricaoImobiliaria;
    private final String codigoCar;
    private final String codigoSigef;
    private final SituacaoFundiaria situacaoFundiaria;
    private final String enderecoCompleto;
    private final String municipioIbge;
    private final BigDecimal areaTerrenoM2;
    private final BigDecimal areaConstruidaM2;
    private final BigDecimal areaGeodesicaM2;
    private final String geometriaGeoJson;

    public BemImovel(String bemId, int version, TipoImovel tipoImovel,
                     String matriculaCartorio, String cartorioRegistro, String comarca,
                     String inscricaoImobiliaria, String codigoCar, String codigoSigef,
                     SituacaoFundiaria situacaoFundiaria, String enderecoCompleto,
                     String municipioIbge, BigDecimal areaTerrenoM2,
                     BigDecimal areaConstruidaM2, BigDecimal areaGeodesicaM2,
                     String geometriaGeoJson) {
        if (bemId == null || bemId.isBlank()) throw new IllegalArgumentException("bemId obrigatório");
        if (tipoImovel == null) throw new IllegalArgumentException("tipoImovel obrigatório");
        if (situacaoFundiaria == null) throw new IllegalArgumentException("situacaoFundiaria obrigatória");
        if (enderecoCompleto == null || enderecoCompleto.isBlank())
            throw new IllegalArgumentException("enderecoCompleto obrigatório");
        if (areaTerrenoM2 != null && areaTerrenoM2.compareTo(BigDecimal.ZERO) < 0)
            throw new IllegalArgumentException("areaTerrenoM2 não pode ser negativa");
        if (areaConstruidaM2 != null && areaConstruidaM2.compareTo(BigDecimal.ZERO) < 0)
            throw new IllegalArgumentException("areaConstruidaM2 não pode ser negativa");

        this.bemId = bemId.trim();
        this.version = version;
        this.tipoImovel = tipoImovel;
        this.matriculaCartorio = trimOrNull(matriculaCartorio);
        this.cartorioRegistro = trimOrNull(cartorioRegistro);
        this.comarca = trimOrNull(comarca);
        this.inscricaoImobiliaria = trimOrNull(inscricaoImobiliaria);
        this.codigoCar = trimOrNull(codigoCar);
        this.codigoSigef = trimOrNull(codigoSigef);
        this.situacaoFundiaria = situacaoFundiaria;
        this.enderecoCompleto = enderecoCompleto.trim();
        this.municipioIbge = trimOrNull(municipioIbge);
        this.areaTerrenoM2 = areaTerrenoM2;
        this.areaConstruidaM2 = areaConstruidaM2;
        this.areaGeodesicaM2 = areaGeodesicaM2;
        this.geometriaGeoJson = geometriaGeoJson;
    }

    private static String trimOrNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    public String getBemId() { return bemId; }
    public int getVersion() { return version; }
    public TipoImovel getTipoImovel() { return tipoImovel; }
    public String getMatriculaCartorio() { return matriculaCartorio; }
    public String getCartorioRegistro() { return cartorioRegistro; }
    public String getComarca() { return comarca; }
    public String getInscricaoImobiliaria() { return inscricaoImobiliaria; }
    public String getCodigoCar() { return codigoCar; }
    public String getCodigoSigef() { return codigoSigef; }
    public SituacaoFundiaria getSituacaoFundiaria() { return situacaoFundiaria; }
    public String getEnderecoCompleto() { return enderecoCompleto; }
    public String getMunicipioIbge() { return municipioIbge; }
    public BigDecimal getAreaTerrenoM2() { return areaTerrenoM2; }
    public BigDecimal getAreaConstruidaM2() { return areaConstruidaM2; }
    public BigDecimal getAreaGeodesicaM2() { return areaGeodesicaM2; }
    public String getGeometriaGeoJson() { return geometriaGeoJson; }
}
