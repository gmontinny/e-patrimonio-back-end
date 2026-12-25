package br.com.gmontinny.infrastructure.persistence.patrimonio;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "parametro_depreciacao")
class ParametroDepreciacaoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "bem_id", nullable = false, length = 50, unique = true)
    String bemId;

    @Column(name = "valor_aquisicao", nullable = false, precision = 15, scale = 2)
    BigDecimal valorAquisicao;

    @Column(name = "valor_residual", nullable = false, precision = 15, scale = 2)
    BigDecimal valorResidual;

    @Column(name = "vida_util_meses", nullable = false)
    int vidaUtilMeses;

    @Column(name = "inicio_depreciacao", nullable = false, length = 7)
    String inicioDepreciacao;

    @Version
    long version;
}
