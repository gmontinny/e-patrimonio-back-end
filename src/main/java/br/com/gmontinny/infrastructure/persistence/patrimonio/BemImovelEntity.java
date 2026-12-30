package br.com.gmontinny.infrastructure.persistence.patrimonio;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "bem_imovel")
public class BemImovelEntity {

    @Id
    @Column(name = "bem_id", length = 50)
    private String bemId;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "tipo_imovel", nullable = false, length = 30)
    private String tipoImovel;

    @Column(name = "matricula_cartorio", length = 60)
    private String matriculaCartorio;

    @Column(name = "cartorio_registro", length = 150)
    private String cartorioRegistro;

    @Column(length = 100)
    private String comarca;

    @Column(name = "inscricao_imobiliaria", length = 60)
    private String inscricaoImobiliaria;

    @Column(name = "codigo_car", length = 80)
    private String codigoCar;

    @Column(name = "codigo_sigef", length = 80)
    private String codigoSigef;

    @Column(name = "situacao_fundiaria", nullable = false, length = 30)
    private String situacaoFundiaria;

    @Column(name = "endereco_completo", nullable = false, length = 300)
    private String enderecoCompleto;

    @Column(name = "municipio_ibge", length = 10)
    private String municipioIbge;

    @Column(name = "area_terreno_m2", precision = 15, scale = 2)
    private BigDecimal areaTerrenoM2;

    @Column(name = "area_construida_m2", precision = 15, scale = 2)
    private BigDecimal areaConstruidaM2;

    @Column(name = "area_geodesica_m2", precision = 15, scale = 2)
    private BigDecimal areaGeodesicaM2;

    @Column(name = "geometria_geojson", length = 100000)
    private String geometriaGeoJson;

    public String getBemId() { return bemId; }
    public void setBemId(String bemId) { this.bemId = bemId; }
    public long getVersion() { return version; }
    public void setVersion(long version) { this.version = version; }
    public String getTipoImovel() { return tipoImovel; }
    public void setTipoImovel(String tipoImovel) { this.tipoImovel = tipoImovel; }
    public String getMatriculaCartorio() { return matriculaCartorio; }
    public void setMatriculaCartorio(String matriculaCartorio) { this.matriculaCartorio = matriculaCartorio; }
    public String getCartorioRegistro() { return cartorioRegistro; }
    public void setCartorioRegistro(String cartorioRegistro) { this.cartorioRegistro = cartorioRegistro; }
    public String getComarca() { return comarca; }
    public void setComarca(String comarca) { this.comarca = comarca; }
    public String getInscricaoImobiliaria() { return inscricaoImobiliaria; }
    public void setInscricaoImobiliaria(String inscricaoImobiliaria) { this.inscricaoImobiliaria = inscricaoImobiliaria; }
    public String getCodigoCar() { return codigoCar; }
    public void setCodigoCar(String codigoCar) { this.codigoCar = codigoCar; }
    public String getCodigoSigef() { return codigoSigef; }
    public void setCodigoSigef(String codigoSigef) { this.codigoSigef = codigoSigef; }
    public String getSituacaoFundiaria() { return situacaoFundiaria; }
    public void setSituacaoFundiaria(String situacaoFundiaria) { this.situacaoFundiaria = situacaoFundiaria; }
    public String getEnderecoCompleto() { return enderecoCompleto; }
    public void setEnderecoCompleto(String enderecoCompleto) { this.enderecoCompleto = enderecoCompleto; }
    public String getMunicipioIbge() { return municipioIbge; }
    public void setMunicipioIbge(String municipioIbge) { this.municipioIbge = municipioIbge; }
    public BigDecimal getAreaTerrenoM2() { return areaTerrenoM2; }
    public void setAreaTerrenoM2(BigDecimal areaTerrenoM2) { this.areaTerrenoM2 = areaTerrenoM2; }
    public BigDecimal getAreaConstruidaM2() { return areaConstruidaM2; }
    public void setAreaConstruidaM2(BigDecimal areaConstruidaM2) { this.areaConstruidaM2 = areaConstruidaM2; }
    public BigDecimal getAreaGeodesicaM2() { return areaGeodesicaM2; }
    public void setAreaGeodesicaM2(BigDecimal areaGeodesicaM2) { this.areaGeodesicaM2 = areaGeodesicaM2; }
    public String getGeometriaGeoJson() { return geometriaGeoJson; }
    public void setGeometriaGeoJson(String geometriaGeoJson) { this.geometriaGeoJson = geometriaGeoJson; }
}
