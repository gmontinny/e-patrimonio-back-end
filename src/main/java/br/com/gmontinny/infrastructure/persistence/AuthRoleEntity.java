package br.com.gmontinny.infrastructure.persistence;

import jakarta.persistence.*;

@Entity
@Table(name = "auth_role")
class AuthRoleEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Integer id;
    @Column(unique = true, nullable = false, length = 50)
    String nome;
    @Column(length = 150)
    String descricao;
    @Version
    long version;
}
