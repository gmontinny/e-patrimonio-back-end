package br.com.gmontinny.infrastructure.persistence.patrimonio;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "termo_responsabilidade")
class TermoResponsabilidadeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "bem_id", nullable = false, length = 50)
    String bemId;

    @Column(name = "guardiao_user_id", nullable = false, length = 36)
    String guardiaoUserId;

    @Column(name = "data_emissao", nullable = false)
    LocalDate dataEmissao;

    @Column(nullable = false, length = 20)
    String situacao;

    @Column(name = "data_encerramento")
    LocalDate dataEncerramento;

    @Version
    long version;
}
