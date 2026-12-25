package br.com.gmontinny.infrastructure.persistence.patrimonio;

import jakarta.persistence.*;

@Entity
@Table(name = "inventario_item")
class InventarioItemEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "inventario_id", nullable = false)
    Long inventarioId;

    @Column(name = "bem_id", nullable = false, length = 50)
    String bemId;

    @Column(nullable = false, length = 20)
    String resultado;

    @Column(length = 500)
    String observacao;
}
