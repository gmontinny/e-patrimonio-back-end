package br.com.gmontinny.domain.patrimonio;

import java.math.BigDecimal;

/**
 * Parâmetro padrão de depreciação por Ente e Conta PCASP (NBC TSP 07 / MCASP).
 */
public class TabelaDepreciacaoPadrao {

    private final Long id;
    private final int version;
    private final Long enteId;
    private final String contaPcasp;
    private final int vidaUtilMeses;
    private final BigDecimal percentualResidual;
    private final boolean depreciavel;

    public TabelaDepreciacaoPadrao(Long enteId, String contaPcasp, int vidaUtilMeses,
                                   BigDecimal percentualResidual, boolean depreciavel) {
        this(null, 0, enteId, contaPcasp, vidaUtilMeses, percentualResidual, depreciavel);
    }

    public TabelaDepreciacaoPadrao(Long id, int version, Long enteId, String contaPcasp,
                                   int vidaUtilMeses, BigDecimal percentualResidual, boolean depreciavel) {
        if (enteId == null || enteId <= 0) throw new IllegalArgumentException("enteId obrigatório");
        if (contaPcasp == null || contaPcasp.isBlank()) throw new IllegalArgumentException("contaPcasp obrigatória");
        if (vidaUtilMeses <= 0) throw new IllegalArgumentException("vidaUtilMeses deve ser positiva");
        if (percentualResidual == null
                || percentualResidual.compareTo(BigDecimal.ZERO) < 0
                || percentualResidual.compareTo(new BigDecimal("100")) >= 0) {
            throw new IllegalArgumentException("percentualResidual deve estar entre 0 e 99.99");
        }
        this.id = id;
        this.version = version;
        this.enteId = enteId;
        this.contaPcasp = contaPcasp.trim();
        this.vidaUtilMeses = vidaUtilMeses;
        this.percentualResidual = percentualResidual;
        this.depreciavel = depreciavel;
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public Long getEnteId() { return enteId; }
    public String getContaPcasp() { return contaPcasp; }
    public int getVidaUtilMeses() { return vidaUtilMeses; }
    public BigDecimal getPercentualResidual() { return percentualResidual; }
    public boolean isDepreciavel() { return depreciavel; }
}
