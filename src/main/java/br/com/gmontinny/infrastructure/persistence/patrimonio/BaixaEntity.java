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

    @Column(name = "usuario_id", nullable = false, length = 36)
    String usuarioId;

    @Column(length = 30)
    String modalidade;

    @Column(name = "processo_administrativo", length = 100)
    String processoAdministrativo;

    @Column(name = "laudo_ata", length = 255)
    String laudoAta;

    @Column(name = "valor_contabil_baixado", precision = 15, scale = 2)
    java.math.BigDecimal valorContabilBaixado;

    @Version
    long version;
}
