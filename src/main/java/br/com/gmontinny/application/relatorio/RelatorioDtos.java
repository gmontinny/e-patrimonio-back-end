package br.com.gmontinny.application.relatorio;

import java.math.BigDecimal;

/**
 * DTOs planos (JavaBeans) utilizados pelo {@code JRBeanCollectionDataSource} no JasperReports 7.x.
 * Mantém os templates .jrxml totalmente independentes de banco de dados e SQL.
 */
public final class RelatorioDtos {

    private RelatorioDtos() {}

    public static class PatrimonioRow {
        private final String tombamento;
        private final String serial;
        private final String situacao;
        private final String statusBaixa;
        private final String contaPcasp;
        private final String material;
        private final String subgrupo;
        private final String grupo;
        private final String marca;
        private final String modelo;
        private final String fornecedor;
        private final String secretaria;
        private final String setor;
        private final String local;
        private final String estadoConservacao;
        private final BigDecimal valorContabil;
        private final String observacao;

        public PatrimonioRow(String tombamento, String serial, String situacao, String statusBaixa,
                             String contaPcasp, String material, String subgrupo, String grupo,
                             String marca, String modelo, String fornecedor, String secretaria,
                             String setor, String local, String estadoConservacao,
                             BigDecimal valorContabil, String observacao) {
            this.tombamento = tombamento;
            this.serial = serial;
            this.situacao = situacao;
            this.statusBaixa = statusBaixa;
            this.contaPcasp = contaPcasp;
            this.material = material;
            this.subgrupo = subgrupo;
            this.grupo = grupo;
            this.marca = marca;
            this.modelo = modelo;
            this.fornecedor = fornecedor;
            this.secretaria = secretaria;
            this.setor = setor;
            this.local = local;
            this.estadoConservacao = estadoConservacao;
            this.valorContabil = valorContabil != null ? valorContabil : BigDecimal.ZERO;
            this.observacao = observacao;
        }

        public String getTombamento() { return tombamento; }
        public String getSerial() { return serial; }
        public String getSituacao() { return situacao; }
        public String getStatusBaixa() { return statusBaixa; }
        public String getContaPcasp() { return contaPcasp; }
        public String getMaterial() { return material; }
        public String getSubgrupo() { return subgrupo; }
        public String getGrupo() { return grupo; }
        public String getMarca() { return marca; }
        public String getModelo() { return modelo; }
        public String getFornecedor() { return fornecedor; }
        public String getSecretaria() { return secretaria; }
        public String getSetor() { return setor; }
        public String getLocal() { return local; }
        public String getEstadoConservacao() { return estadoConservacao; }
        public BigDecimal getValorContabil() { return valorContabil; }
        public String getObservacao() { return observacao; }
    }

    public static class PatrimonioSinteticoRow {
        private final String agrupador;
        private final int quantidadeAtivos;
        private final int quantidadeBaixados;
        private final int quantidadeTotal;
        private final BigDecimal valorTotal;

        public PatrimonioSinteticoRow(String agrupador, int quantidadeAtivos, int quantidadeBaixados,
                                      int quantidadeTotal, BigDecimal valorTotal) {
            this.agrupador = agrupador;
            this.quantidadeAtivos = quantidadeAtivos;
            this.quantidadeBaixados = quantidadeBaixados;
            this.quantidadeTotal = quantidadeTotal;
            this.valorTotal = valorTotal != null ? valorTotal : BigDecimal.ZERO;
        }

        public String getAgrupador() { return agrupador; }
        public int getQuantidadeAtivos() { return quantidadeAtivos; }
        public int getQuantidadeBaixados() { return quantidadeBaixados; }
        public int getQuantidadeTotal() { return quantidadeTotal; }
        public BigDecimal getValorTotal() { return valorTotal; }
    }

    public static class TransferenciaRow {
        private final Long id;
        private final String bemId;
        private final String material;
        private final String localOrigem;
        private final String localDestino;
        private final String data;
        private final String situacao;
        private final String motivo;
        private final String usuario;
        private final String coordenadasDestino;

        public TransferenciaRow(Long id, String bemId, String material, String localOrigem,
                                String localDestino, String data, String situacao, String motivo,
                                String usuario, String coordenadasDestino) {
            this.id = id;
            this.bemId = bemId;
            this.material = material;
            this.localOrigem = localOrigem;
            this.localDestino = localDestino;
            this.data = data;
            this.situacao = situacao;
            this.motivo = motivo;
            this.usuario = usuario;
            this.coordenadasDestino = coordenadasDestino;
        }

        public Long getId() { return id; }
        public String getBemId() { return bemId; }
        public String getMaterial() { return material; }
        public String getLocalOrigem() { return localOrigem; }
        public String getLocalDestino() { return localDestino; }
        public String getData() { return data; }
        public String getSituacao() { return situacao; }
        public String getMotivo() { return motivo; }
        public String getUsuario() { return usuario; }
        public String getCoordenadasDestino() { return coordenadasDestino; }
    }

    public static class TransferenciaSinteticoRow {
        private final String localDestino;
        private final int emTransito;
        private final int recebidas;
        private final int recusadas;
        private final int total;

        public TransferenciaSinteticoRow(String localDestino, int emTransito, int recebidas, int recusadas, int total) {
            this.localDestino = localDestino;
            this.emTransito = emTransito;
            this.recebidas = recebidas;
            this.recusadas = recusadas;
            this.total = total;
        }

        public String getLocalDestino() { return localDestino; }
        public int getEmTransito() { return emTransito; }
        public int getRecebidas() { return recebidas; }
        public int getRecusadas() { return recusadas; }
        public int getTotal() { return total; }
    }

    public static class BaixaRow {
        private final Long id;
        private final String bemId;
        private final String material;
        private final String data;
        private final String hora;
        private final String modalidade;
        private final String processoAdministrativo;
        private final String laudoAta;
        private final BigDecimal valorContabilBaixado;
        private final String usuario;

        public BaixaRow(Long id, String bemId, String material, String data, String hora,
                        String modalidade, String processoAdministrativo, String laudoAta,
                        BigDecimal valorContabilBaixado, String usuario) {
            this.id = id;
            this.bemId = bemId;
            this.material = material;
            this.data = data;
            this.hora = hora;
            this.modalidade = modalidade;
            this.processoAdministrativo = processoAdministrativo;
            this.laudoAta = laudoAta;
            this.valorContabilBaixado = valorContabilBaixado != null ? valorContabilBaixado : BigDecimal.ZERO;
            this.usuario = usuario;
        }

        public Long getId() { return id; }
        public String getBemId() { return bemId; }
        public String getMaterial() { return material; }
        public String getData() { return data; }
        public String getHora() { return hora; }
        public String getModalidade() { return modalidade; }
        public String getProcessoAdministrativo() { return processoAdministrativo; }
        public String getLaudoAta() { return laudoAta; }
        public BigDecimal getValorContabilBaixado() { return valorContabilBaixado; }
        public String getUsuario() { return usuario; }
    }

    public static class BaixaSinteticoRow {
        private final String modalidade;
        private final int quantidade;
        private final BigDecimal valorTotalBaixado;

        public BaixaSinteticoRow(String modalidade, int quantidade, BigDecimal valorTotalBaixado) {
            this.modalidade = modalidade;
            this.quantidade = quantidade;
            this.valorTotalBaixado = valorTotalBaixado != null ? valorTotalBaixado : BigDecimal.ZERO;
        }

        public String getModalidade() { return modalidade; }
        public int getQuantidade() { return quantidade; }
        public BigDecimal getValorTotalBaixado() { return valorTotalBaixado; }
    }

    public static class TermoResponsabilidadeRow {
        private final String bemId;
        private final String serial;
        private final String material;
        private final String marcaModelo;
        private final String local;
        private final String setor;
        private final String secretaria;
        private final String estadoConservacao;
        private final BigDecimal valorContabil;
        private final String guardiaoNome;
        private final String guardiaoCpf;
        private final String dataEmissao;
        private final String situacaoTermo;

        public TermoResponsabilidadeRow(String bemId, String serial, String material, String marcaModelo,
                                        String local, String setor, String secretaria,
                                        String estadoConservacao, BigDecimal valorContabil,
                                        String guardiaoNome, String guardiaoCpf,
                                        String dataEmissao, String situacaoTermo) {
            this.bemId = bemId;
            this.serial = serial;
            this.material = material;
            this.marcaModelo = marcaModelo;
            this.local = local;
            this.setor = setor;
            this.secretaria = secretaria;
            this.estadoConservacao = estadoConservacao;
            this.valorContabil = valorContabil != null ? valorContabil : BigDecimal.ZERO;
            this.guardiaoNome = guardiaoNome;
            this.guardiaoCpf = guardiaoCpf;
            this.dataEmissao = dataEmissao;
            this.situacaoTermo = situacaoTermo;
        }

        public String getBemId() { return bemId; }
        public String getSerial() { return serial; }
        public String getMaterial() { return material; }
        public String getMarcaModelo() { return marcaModelo; }
        public String getLocal() { return local; }
        public String getSetor() { return setor; }
        public String getSecretaria() { return secretaria; }
        public String getEstadoConservacao() { return estadoConservacao; }
        public BigDecimal getValorContabil() { return valorContabil; }
        public String getGuardiaoNome() { return guardiaoNome; }
        public String getGuardiaoCpf() { return guardiaoCpf; }
        public String getDataEmissao() { return dataEmissao; }
        public String getSituacaoTermo() { return situacaoTermo; }
    }

    public static class DepreciacaoPcaspRow {
        private final String contaPcasp;
        private final int quantidadeBens;
        private final BigDecimal valorAquisicaoTotal;
        private final BigDecimal ajustesValorTotal;
        private final BigDecimal depreciacaoPeriodoTotal;
        private final BigDecimal depreciacaoAcumuladaTotal;
        private final BigDecimal valorContabilLiquidoTotal;

        public DepreciacaoPcaspRow(String contaPcasp, int quantidadeBens, BigDecimal valorAquisicaoTotal,
                                   BigDecimal depreciacaoPeriodoTotal, BigDecimal depreciacaoAcumuladaTotal,
                                   BigDecimal valorContabilLiquidoTotal) {
            this(contaPcasp, quantidadeBens, valorAquisicaoTotal, BigDecimal.ZERO,
                    depreciacaoPeriodoTotal, depreciacaoAcumuladaTotal, valorContabilLiquidoTotal);
        }

        public DepreciacaoPcaspRow(String contaPcasp, int quantidadeBens, BigDecimal valorAquisicaoTotal,
                                   BigDecimal ajustesValorTotal, BigDecimal depreciacaoPeriodoTotal,
                                   BigDecimal depreciacaoAcumuladaTotal, BigDecimal valorContabilLiquidoTotal) {
            this.contaPcasp = contaPcasp;
            this.quantidadeBens = quantidadeBens;
            this.valorAquisicaoTotal = valorAquisicaoTotal != null ? valorAquisicaoTotal : BigDecimal.ZERO;
            this.ajustesValorTotal = ajustesValorTotal != null ? ajustesValorTotal : BigDecimal.ZERO;
            this.depreciacaoPeriodoTotal = depreciacaoPeriodoTotal != null ? depreciacaoPeriodoTotal : BigDecimal.ZERO;
            this.depreciacaoAcumuladaTotal = depreciacaoAcumuladaTotal != null ? depreciacaoAcumuladaTotal : BigDecimal.ZERO;
            this.valorContabilLiquidoTotal = valorContabilLiquidoTotal != null ? valorContabilLiquidoTotal : BigDecimal.ZERO;
        }

        public String getContaPcasp() { return contaPcasp; }
        public int getQuantidadeBens() { return quantidadeBens; }
        public BigDecimal getValorAquisicaoTotal() { return valorAquisicaoTotal; }
        public BigDecimal getAjustesValorTotal() { return ajustesValorTotal; }
        public BigDecimal getDepreciacaoPeriodoTotal() { return depreciacaoPeriodoTotal; }
        public BigDecimal getDepreciacaoAcumuladaTotal() { return depreciacaoAcumuladaTotal; }
        public BigDecimal getValorContabilLiquidoTotal() { return valorContabilLiquidoTotal; }
    }

    public static class ImovelRow {
        private final String bemId;
        private final String tipoImovel;
        private final String matriculaCartorio;
        private final String comarca;
        private final String situacaoFundiaria;
        private final String enderecoCompleto;
        private final BigDecimal areaTerrenoM2;
        private final BigDecimal areaConstruidaM2;
        private final BigDecimal areaGeodesicaM2;
        private final BigDecimal valorContabil;

        public ImovelRow(String bemId, String tipoImovel, String matriculaCartorio, String comarca,
                         String situacaoFundiaria, String enderecoCompleto,
                         BigDecimal areaTerrenoM2, BigDecimal areaConstruidaM2,
                         BigDecimal areaGeodesicaM2, BigDecimal valorContabil) {
            this.bemId = bemId;
            this.tipoImovel = tipoImovel;
            this.matriculaCartorio = matriculaCartorio;
            this.comarca = comarca;
            this.situacaoFundiaria = situacaoFundiaria;
            this.enderecoCompleto = enderecoCompleto;
            this.areaTerrenoM2 = areaTerrenoM2 != null ? areaTerrenoM2 : BigDecimal.ZERO;
            this.areaConstruidaM2 = areaConstruidaM2 != null ? areaConstruidaM2 : BigDecimal.ZERO;
            this.areaGeodesicaM2 = areaGeodesicaM2 != null ? areaGeodesicaM2 : BigDecimal.ZERO;
            this.valorContabil = valorContabil != null ? valorContabil : BigDecimal.ZERO;
        }

        public String getBemId() { return bemId; }
        public String getTipoImovel() { return tipoImovel; }
        public String getMatriculaCartorio() { return matriculaCartorio; }
        public String getComarca() { return comarca; }
        public String getSituacaoFundiaria() { return situacaoFundiaria; }
        public String getEnderecoCompleto() { return enderecoCompleto; }
        public BigDecimal getAreaTerrenoM2() { return areaTerrenoM2; }
        public BigDecimal getAreaConstruidaM2() { return areaConstruidaM2; }
        public BigDecimal getAreaGeodesicaM2() { return areaGeodesicaM2; }
        public BigDecimal getValorContabil() { return valorContabil; }
    }

    public static class InventarioItemRow {
        private final String bemId;
        private final String material;
        private final String local;
        private final String situacaoBem;
        private final String resultado;
        private final String observacao;

        public InventarioItemRow(String bemId, String material, String local,
                                 String situacaoBem, String resultado, String observacao) {
            this.bemId = bemId;
            this.material = material;
            this.local = local;
            this.situacaoBem = situacaoBem;
            this.resultado = resultado;
            this.observacao = observacao;
        }

        public String getBemId() { return bemId; }
        public String getMaterial() { return material; }
        public String getLocal() { return local; }
        public String getSituacaoBem() { return situacaoBem; }
        public String getResultado() { return resultado; }
        public String getObservacao() { return observacao; }
    }
}
