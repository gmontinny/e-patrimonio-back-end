package br.com.gmontinny.infrastructure.persistence.integracao;

import jakarta.persistence.*;

@Entity
@Table(name = "tce_mapeamento_dominio",
       uniqueConstraints = @UniqueConstraint(
               name = "uq_mapeamento_tce_enum",
               columnNames = {"tce_codigo", "layout_versao", "enum_interno"}))
class MapeamentoDominioTceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Version
    long version;

    @Column(name = "tce_codigo", nullable = false, length = 30)
    String tceCodigo;

    @Column(name = "layout_versao", nullable = false, length = 10)
    String layoutVersao;

    @Column(name = "enum_interno", nullable = false, length = 100)
    String enumInterno;

    @Column(name = "codigo_tce", nullable = false, length = 20)
    String codigoTce;

    @Column(length = 200)
    String descricao;
}
