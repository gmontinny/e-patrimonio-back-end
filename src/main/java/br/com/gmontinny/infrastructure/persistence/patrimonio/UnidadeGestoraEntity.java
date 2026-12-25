package br.com.gmontinny.infrastructure.persistence.patrimonio;

import jakarta.persistence.*;

@Entity
@Table(name = "unidade_gestora")
class UnidadeGestoraEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "ente_id", nullable = false)
    Long enteId;

    @Column(nullable = false, length = 20)
    String codigo;

    @Column(nullable = false, length = 150)
    String nome;

    @Version
    long version;
}
