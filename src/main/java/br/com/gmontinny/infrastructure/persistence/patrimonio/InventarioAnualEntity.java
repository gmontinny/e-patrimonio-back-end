package br.com.gmontinny.infrastructure.persistence.patrimonio;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "inventario_anual")
class InventarioAnualEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "unidade_gestora_id", nullable = false)
    Long unidadeGestoraId;

    @Column(nullable = false)
    int exercicio;

    @Column(name = "numero_portaria", nullable = false, length = 50)
    String numeroPortaria;

    @Column(nullable = false, length = 20)
    String situacao;

    @Column(name = "data_inicio", nullable = false)
    LocalDate dataInicio;

    @Column(name = "data_encerramento")
    LocalDate dataEncerramento;

    @Version
    long version;
}
