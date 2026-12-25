package br.com.gmontinny.domain.patrimonio;

import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;

public class BemPatrimonial {

    public enum Situacao { ATIVO, INATIVO }

    public enum TipoIncorporacao {
        COMPRA, DOACAO, CESSAO, PERMUTA, TRANSFERENCIA_EXTERNA, FABRICACAO_PROPRIA, COMODATO
    }

    public enum EstadoConservacao { OTIMO, BOM, REGULAR, PRECARIO }

    public enum ClassificacaoInservibilidade { OCIOSO, RECUPERAVEL, ANTIECONOMICO, IRRECUPERAVEL }

    private final String id;
    private final int version;
    private String serial;
    private Situacao situacao;
    private boolean statusBaixa;
    private String observacao;
    private String imagem;
    private final Long materialId;
    private final Long modeloId;
    private final Long fornecedorId;
    private Long localId;
    private CoordenadaGeografica coordenada;

    // Fase 8 — campos públicos nacionais
    private final Long unidadeGestoraId;
    private final String contaPcasp;
    private final TipoIncorporacao tipoIncorporacao;
    private final java.time.LocalDate dataAquisicao;
    private final String numeroEmpenho;
    private final String notaFiscal;
    private final String processoAdministrativo;
    private EstadoConservacao estadoConservacao;
    private ClassificacaoInservibilidade classificacaoInservibilidade;
    private final boolean depreciavel;

    /** Construtor legado — mantém compatibilidade com código existente */
    public BemPatrimonial(String id, String serial, Situacao situacao,
                          String observacao, String imagem,
                          Long materialId, Long modeloId,
                          Long fornecedorId, Long localId) {
        this(id, 0, serial, situacao, false, observacao, imagem,
                materialId, modeloId, fornecedorId, localId, null,
                null, null, null, null, null, null, null, null, true);
    }

    /** Construtor de reconstituição legado — mantém compatibilidade */
    public BemPatrimonial(String id, int version, String serial, Situacao situacao,
                          boolean statusBaixa, String observacao, String imagem,
                          Long materialId, Long modeloId, Long fornecedorId,
                          Long localId, CoordenadaGeografica coordenada) {
        this(id, version, serial, situacao, statusBaixa, observacao, imagem,
                materialId, modeloId, fornecedorId, localId, coordenada,
                null, null, null, null, null, null, null, null, true);
    }

    /** Construtor completo Fase 8 */
    public BemPatrimonial(String id, int version, String serial, Situacao situacao,
                          boolean statusBaixa, String observacao, String imagem,
                          Long materialId, Long modeloId, Long fornecedorId,
                          Long localId, CoordenadaGeografica coordenada,
                          Long unidadeGestoraId, String contaPcasp,
                          TipoIncorporacao tipoIncorporacao,
                          java.time.LocalDate dataAquisicao,
                          String numeroEmpenho, String notaFiscal,
                          String processoAdministrativo,
                          EstadoConservacao estadoConservacao,
                          boolean depreciavel) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("número do patrimônio obrigatório");
        if (id.length() > 50) throw new IllegalArgumentException("número do patrimônio muito longo");
        if (version < 0) throw new IllegalArgumentException("version inválido");
        if (situacao == null) throw new IllegalArgumentException("situação obrigatória");
        if (materialId == null || materialId <= 0) throw new IllegalArgumentException("material obrigatório");
        if (modeloId == null || modeloId <= 0) throw new IllegalArgumentException("modelo obrigatório");
        if (fornecedorId == null || fornecedorId <= 0) throw new IllegalArgumentException("fornecedor obrigatório");
        if (localId == null || localId <= 0) throw new IllegalArgumentException("local obrigatório");
        this.id = id.trim();
        this.version = version;
        this.serial = serial != null ? serial.trim() : null;
        this.situacao = situacao;
        this.statusBaixa = statusBaixa;
        this.observacao = observacao;
        this.imagem = imagem;
        this.materialId = materialId;
        this.modeloId = modeloId;
        this.fornecedorId = fornecedorId;
        this.localId = localId;
        this.coordenada = coordenada;
        this.unidadeGestoraId = unidadeGestoraId;
        this.contaPcasp = contaPcasp;
        this.tipoIncorporacao = tipoIncorporacao;
        this.dataAquisicao = dataAquisicao;
        this.numeroEmpenho = numeroEmpenho;
        this.notaFiscal = notaFiscal;
        this.processoAdministrativo = processoAdministrativo;
        this.estadoConservacao = estadoConservacao;
        this.classificacaoInservibilidade = null;
        this.depreciavel = depreciavel;
    }

    public void transferir(Long novoLocalId, CoordenadaGeografica coordenadaDestino) {
        if (statusBaixa) throw new IllegalStateException("bem com baixa não pode ser transferido");
        if (novoLocalId == null || novoLocalId <= 0) throw new IllegalArgumentException("local destino obrigatório");
        this.localId = novoLocalId;
        this.coordenada = coordenadaDestino;
    }

    public void baixar() {
        if (statusBaixa) throw new IllegalStateException("bem já possui baixa");
        this.statusBaixa = true;
        this.situacao = Situacao.INATIVO;
    }

    public void atualizar(Situacao situacao, String serial, String observacao, String imagem) {
        if (statusBaixa) throw new IllegalStateException("bem com baixa não pode ser alterado");
        if (situacao == null) throw new IllegalArgumentException("situação obrigatória");
        this.situacao = situacao;
        this.serial = serial != null ? serial.trim() : null;
        this.observacao = observacao;
        this.imagem = imagem;
    }

    public void classificarConservacao(EstadoConservacao estado) {
        if (estado == null) throw new IllegalArgumentException("estado de conservação obrigatório");
        this.estadoConservacao = estado;
    }

    public void classificarInservibilidade(ClassificacaoInservibilidade classificacao) {
        if (classificacao == null) throw new IllegalArgumentException("classificação de inservibilidade obrigatória");
        this.classificacaoInservibilidade = classificacao;
    }

    public String getId() { return id; }
    public int getVersion() { return version; }
    public String getSerial() { return serial; }
    public Situacao getSituacao() { return situacao; }
    public boolean isStatusBaixa() { return statusBaixa; }
    public String getObservacao() { return observacao; }
    public String getImagem() { return imagem; }
    public Long getMaterialId() { return materialId; }
    public Long getModeloId() { return modeloId; }
    public Long getFornecedorId() { return fornecedorId; }
    public Long getLocalId() { return localId; }
    public CoordenadaGeografica getCoordenada() { return coordenada; }
    public Long getUnidadeGestoraId() { return unidadeGestoraId; }
    public String getContaPcasp() { return contaPcasp; }
    public TipoIncorporacao getTipoIncorporacao() { return tipoIncorporacao; }
    public java.time.LocalDate getDataAquisicao() { return dataAquisicao; }
    public String getNumeroEmpenho() { return numeroEmpenho; }
    public String getNotaFiscal() { return notaFiscal; }
    public String getProcessoAdministrativo() { return processoAdministrativo; }
    public EstadoConservacao getEstadoConservacao() { return estadoConservacao; }
    public ClassificacaoInservibilidade getClassificacaoInservibilidade() { return classificacaoInservibilidade; }
    public boolean isDepreciavel() { return depreciavel; }
}
