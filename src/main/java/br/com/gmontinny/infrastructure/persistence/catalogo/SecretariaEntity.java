package br.com.gmontinny.infrastructure.persistence.catalogo;

import jakarta.persistence.*;

@Entity
@Table(name = "catalogo_secretaria")
class SecretariaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false, length = 255)
    String descricao;

    @Column(length = 20)
    String sigla;

    @Column(name = "unidade_gestora_id")
    Long unidadeGestoraId;

    @Version
    long version;
}
