package br.com.gmontinny.infrastructure.persistence.patrimonio;

import jakarta.persistence.*;

@Entity
@Table(name = "ente")
class EnteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false, length = 150)
    String nome;

    @Column(nullable = false, length = 2)
    String uf;

    @Column(name = "codigo_ibge", nullable = false, length = 10, unique = true)
    String codigoIbge;

    @Column(nullable = false, length = 20)
    String esfera;

    @Column(nullable = false, length = 18, unique = true)
    String cnpj;

    @Version
    long version;
}
