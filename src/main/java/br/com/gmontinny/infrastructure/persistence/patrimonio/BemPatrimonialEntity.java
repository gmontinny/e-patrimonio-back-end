package br.com.gmontinny.infrastructure.persistence.patrimonio;

import jakarta.persistence.*;

@Entity
@Table(name = "bem_patrimonial")
class BemPatrimonialEntity {

    @Id
    @Column(length = 50)
    String id;

    @Column(length = 100, unique = true)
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

    @Version
    long version;
}
