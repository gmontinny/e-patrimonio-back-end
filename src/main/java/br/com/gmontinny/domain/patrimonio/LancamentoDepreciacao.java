package br.com.gmontinny.domain.patrimonio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;

public class LancamentoDepreciacao {

    private final Long id;
    private final int version;
    private final String bemId;
    private final YearMonth competencia;
    private final BigDecimal valorDepreciadoPeriodo;
    private final BigDecimal depreciacaoAcumulada;
    private final BigDecimal valorContabilLiquido;

    public LancamentoDepreciacao(String bemId, YearMonth competencia,
                                 BigDecimal valorDepreciadoPeriodo,
                                 BigDecimal depreciacaoAcumulada,
                                 BigDecimal valorResidual,
                                 BigDecimal valorAquisicao) {
        this(null, 0, bemId, competencia, valorDepreciadoPeriodo,
                depreciacaoAcumulada, valorResidual, valorAquisicao);
    }

    public LancamentoDepreciacao(Long id, int version, String bemId, YearMonth competencia,
                                 BigDecimal valorDepreciadoPeriodo,
                                 BigDecimal depreciacaoAcumulada,
                                 BigDecimal valorResidual,
                                 BigDecimal valorAquisicao) {
        if (bemId == null || bemId.isBlank()) throw new IllegalArgumentException("bem obrigatório");
        if (competencia == null) throw new IllegalArgumentException("competência obrigatória");
        if (valorDepreciadoPeriodo == null || valorDepreciadoPeriodo.compareTo(BigDecimal.ZERO) < 0)
            throw new IllegalArgumentException("valor depreciado no período não pode ser negativo");
        if (depreciacaoAcumulada == null || depreciacaoAcumulada.compareTo(BigDecimal.ZERO) < 0)
            throw new IllegalArgumentException("depreciação acumulada não pode ser negativa");
        BigDecimal liquido = valorAquisicao.subtract(depreciacaoAcumulada)
                .setScale(2, RoundingMode.HALF_UP);
        if (liquido.compareTo(valorResidual) < 0)
            throw new IllegalStateException("valor contábil líquido não pode ficar abaixo do valor residual");
        this.id = id;
        this.version = version;
        this.bemId = bemId.trim();
        this.competencia = competencia;
        this.valorDepreciadoPeriodo = valorDepreciadoPeriodo.setScale(2, RoundingMode.HALF_UP);
        this.depreciacaoAcumulada = depreciacaoAcumulada.setScale(2, RoundingMode.HALF_UP);
        this.valorContabilLiquido = liquido;
    }

    /** Construtor de reconstituição (sem revalidar residual/aquisição — dados já validados na origem) */
    public static LancamentoDepreciacao reconstituir(Long id, int version, String bemId,
                                                     YearMonth competencia,
                                                     BigDecimal valorDepreciadoPeriodo,
                                                     BigDecimal depreciacaoAcumulada,
                                                     BigDecimal valorContabilLiquido) {
        return new LancamentoDepreciacao(id, version, bemId, competencia,
                valorDepreciadoPeriodo, depreciacaoAcumulada, valorContabilLiquido);
    }

    private LancamentoDepreciacao(Long id, int version, String bemId, YearMonth competencia,
                                  BigDecimal valorDepreciadoPeriodo, BigDecimal depreciacaoAcumulada,
                                  BigDecimal valorContabilLiquido) {
        this.id = id;
        this.version = version;
        this.bemId = bemId;
        this.competencia = competencia;
        this.valorDepreciadoPeriodo = valorDepreciadoPeriodo;
        this.depreciacaoAcumulada = depreciacaoAcumulada;
        this.valorContabilLiquido = valorContabilLiquido;
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getBemId() { return bemId; }
    public YearMonth getCompetencia() { return competencia; }
    public BigDecimal getValorDepreciadoPeriodo() { return valorDepreciadoPeriodo; }
    public BigDecimal getDepreciacaoAcumulada() { return depreciacaoAcumulada; }
    public BigDecimal getValorContabilLiquido() { return valorContabilLiquido; }
}
