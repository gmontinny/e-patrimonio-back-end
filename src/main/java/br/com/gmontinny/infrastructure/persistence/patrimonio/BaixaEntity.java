package br.com.gmontinny.infrastructure.persistence.patrimonio;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "baixa_bem")
class BaixaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "bem_id", nullable = false, length = 50, unique = true)
    String bemId;

    @Column(nullable = false)
    LocalDate data;

    @Column(nullable = false)
    LocalTime hora;

    @Column(name = "usuario_id", nullable = false)
    Long usuarioId;

    @Version
    long version;
}
