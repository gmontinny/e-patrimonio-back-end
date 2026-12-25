package br.com.gmontinny.infrastructure.persistence;

import jakarta.persistence.*;

@Entity
@Table(name = "auth_recurso")
class AuthRecursoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Integer id;
    @Column(unique = true, nullable = false, length = 64)
    String nome;
    @Column(nullable = false, length = 150)
    String descricao;
    @Column(nullable = false)
    int ordem;
    @Column(length = 64)
    String icone;
    @Column(length = 255)
    String url;
    @Version
    long version;
}
