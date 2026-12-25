package br.com.gmontinny.infrastructure.persistence;

import jakarta.persistence.*;
import java.io.Serializable;

@Entity
@Table(name = "auth_permissao")
@IdClass(AuthPermissionEntity.PK.class)
class AuthPermissionEntity {

    @Id
    @Column(name = "user_id", length = 36)
    String userId;
    @Id
    @Column(name = "recurso_id")
    Integer recursoId;
    @Column(name = "pode_inserir", nullable = false)
    boolean podeInserir;
    @Column(name = "pode_consultar", nullable = false)
    boolean podeConsultar;
    @Column(name = "pode_alterar", nullable = false)
    boolean podeAlterar;
    @Column(name = "pode_excluir", nullable = false)
    boolean podeExcluir;
    @Version
    long version;

    record PK(String userId, Integer recursoId) implements Serializable {}
}
