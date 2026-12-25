package br.com.gmontinny.domain.patrimonio;

import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;

public class BemPatrimonial {

    public enum Situacao { ATIVO, INATIVO }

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

    public BemPatrimonial(String id, String serial, Situacao situacao,
                          String observacao, String imagem,
                          Long materialId, Long modeloId,
                          Long fornecedorId, Long localId) {
        this(id, 0, serial, situacao, false, observacao, imagem,
                materialId, modeloId, fornecedorId, localId, null);
    }

    public BemPatrimonial(String id, int version, String serial, Situacao situacao,
                          boolean statusBaixa, String observacao, String imagem,
                          Long materialId, Long modeloId, Long fornecedorId,
                          Long localId, CoordenadaGeografica coordenada) {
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
}
