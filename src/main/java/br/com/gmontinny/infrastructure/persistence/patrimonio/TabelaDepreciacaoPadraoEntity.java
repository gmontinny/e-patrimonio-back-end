package br.com.gmontinny.infrastructure.persistence.patrimonio;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "tabela_depreciacao_padrao")
public class TabelaDepreciacaoPadraoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "ente_id", nullable = false)
    private Long enteId;

    @Column(name = "conta_pcasp", nullable = false, length = 30)
    private String contaPcasp;

    @Column(name = "vida_util_meses", nullable = false)
    private int vidaUtilMeses;

    @Column(name = "percentual_residual", nullable = false, precision = 5, scale = 2)
    private BigDecimal percentualResidual;

    @Column(nullable = false)
    private boolean depreciavel = true;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public long getVersion() { return version; }
    public void setVersion(long version) { this.version = version; }

    public Long getEnteId() { return enteId; }
    public void setEnteId(Long enteId) { this.enteId = enteId; }

    public String getContaPcasp() { return contaPcasp; }
    public void setContaPcasp(String contaPcasp) { this.contaPcasp = contaPcasp; }

    public int getVidaUtilMeses() { return vidaUtilMeses; }
    public void setVidaUtilMeses(int vidaUtilMeses) { this.vidaUtilMeses = vidaUtilMeses; }

    public BigDecimal getPercentualResidual() { return percentualResidual; }
    public void setPercentualResidual(BigDecimal percentualResidual) { this.percentualResidual = percentualResidual; }

    public boolean isDepreciavel() { return depreciavel; }
    public void setDepreciavel(boolean depreciavel) { this.depreciavel = depreciavel; }
}
