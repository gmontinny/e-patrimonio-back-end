package br.com.gmontinny.infrastructure.persistence.catalogo;

import jakarta.persistence.*;

@Entity
@Table(name = "catalogo_subgrupo")
class SubgrupoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false, length = 255)
    String descricao;

    @Column(name = "grupo_id")
    Long grupoId;

    @Version
    long version;
}
