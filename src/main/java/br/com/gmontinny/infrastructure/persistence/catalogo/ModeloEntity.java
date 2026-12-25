package br.com.gmontinny.infrastructure.persistence.catalogo;

import jakarta.persistence.*;

@Entity
@Table(name = "catalogo_modelo")
class ModeloEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false, length = 255)
    String descricao;

    @Column(name = "marca_id", nullable = false)
    Long marcaId;

    @Version
    long version;
}
