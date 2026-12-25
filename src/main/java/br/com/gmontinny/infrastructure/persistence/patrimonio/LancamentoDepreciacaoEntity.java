package br.com.gmontinny.infrastructure.persistence.patrimonio;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "lancamento_depreciacao",
       uniqueConstraints = @UniqueConstraint(columnNames = {"bem_id", "competencia"}))
class LancamentoDepreciacaoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "bem_id", nullable = false, length = 50)
    String bemId;

    @Column(nullable = false, length = 7)
    String competencia;

    @Column(name = "valor_depreciado_periodo", nullable = false, precision = 15, scale = 2)
    BigDecimal valorDepreciadoPeriodo;

    @Column(name = "depreciacao_acumulada", nullable = false, precision = 15, scale = 2)
    BigDecimal depreciacaoAcumulada;

    @Column(name = "valor_contabil_liquido", nullable = false, precision = 15, scale = 2)
    BigDecimal valorContabilLiquido;

    @Version
    long version;
}
