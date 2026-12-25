package br.com.gmontinny.infrastructure.persistence.patrimonio;

import jakarta.persistence.*;

@Entity
@Table(name = "bem_patrimonial")
class BemPatrimonialEntity {

    @Id
    @Column(length = 50)
    String id;

    @Column(length = 100)
    String serial;

    @Column(nullable = false, length = 10)
    String situacao;

    @Column(name = "status_baixa", nullable = false)
    boolean statusBaixa;

    @Column(length = 500)
    String observacao;

    @Column(length = 255)
    String imagem;

    @Column(name = "material_id", nullable = false)
    Long materialId;

    @Column(name = "modelo_id", nullable = false)
    Long modeloId;

    @Column(name = "fornecedor_id", nullable = false)
    Long fornecedorId;

    @Column(name = "local_id", nullable = false)
    Long localId;

    @Column(name = "coordenada_lat")
    Double coordenadaLat;

    @Column(name = "coordenada_lon")
    Double coordenadaLon;

    // Fase 8
    @Column(name = "unidade_gestora_id")
    Long unidadeGestoraId;

    @Column(name = "conta_pcasp", length = 20)
    String contaPcasp;

    @Column(name = "tipo_incorporacao", length = 30)
    String tipoIncorporacao;

    @Column(name = "data_aquisicao")
    java.time.LocalDate dataAquisicao;

    @Column(name = "numero_empenho", length = 50)
    String numeroEmpenho;

    @Column(name = "nota_fiscal", length = 50)
    String notaFiscal;

    @Column(name = "processo_administrativo", length = 100)
    String processoAdministrativo;

    @Column(name = "estado_conservacao", length = 20)
    String estadoConservacao;

    @Column(name = "classificacao_inservibilidade", length = 30)
    String classificacaoInservibilidade;

    @Column(nullable = false)
    boolean depreciavel = true;

    @Version
    long version;
}
