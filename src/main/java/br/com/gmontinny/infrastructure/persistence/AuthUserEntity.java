package br.com.gmontinny.infrastructure.persistence;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "auth_user")
class AuthUserEntity {

    @Id
    String id;
    @Column(unique = true, nullable = false, length = 11)
    String cpf;
    @Column(nullable = false, length = 100)
    String nome;
    @Column(unique = true, nullable = false, length = 150)
    String email;
    @Column(length = 255)
    String imagem;
    @Column(name = "data_cadastro", nullable = false)
    LocalDate dataCadastro;
    @Column(name = "password_hash", nullable = false, length = 100)
    String passwordHash;
    @Column(nullable = false)
    boolean active;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "role_id")
    AuthRoleEntity role;
    @Version
    long version;
}
