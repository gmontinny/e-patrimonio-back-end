package br.com.gmontinny.domain.patrimonio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;

public class ParametroDepreciacao {

    private final Long id;
    private final int version;
    private final String bemId;
    private final BigDecimal valorAquisicao;
    private final BigDecimal valorResidual;
    private final int vidaUtilMeses;
    private final YearMonth inicioDepreciacao;

    public ParametroDepreciacao(String bemId, BigDecimal valorAquisicao,
                                BigDecimal valorResidual, int vidaUtilMeses,
                                YearMonth inicioDepreciacao) {
        this(null, 0, bemId, valorAquisicao, valorResidual, vidaUtilMeses, inicioDepreciacao);
    }

    public ParametroDepreciacao(Long id, int version, String bemId, BigDecimal valorAquisicao,
                                BigDecimal valorResidual, int vidaUtilMeses,
                                YearMonth inicioDepreciacao) {
        if (bemId == null || bemId.isBlank()) throw new IllegalArgumentException("bem obrigatório");
        if (valorAquisicao == null || valorAquisicao.compareTo(BigDecimal.ZERO) <= 0)
            throw new IllegalArgumentException("valor de aquisição deve ser positivo");
        if (valorResidual == null || valorResidual.compareTo(BigDecimal.ZERO) < 0)
            throw new IllegalArgumentException("valor residual não pode ser negativo");
        if (valorResidual.compareTo(valorAquisicao) >= 0)
            throw new IllegalArgumentException("valor residual deve ser menor que o valor de aquisição");
        if (vidaUtilMeses <= 0)
            throw new IllegalArgumentException("vida útil deve ser maior que zero");
        if (inicioDepreciacao == null)
            throw new IllegalArgumentException("início da depreciação obrigatório");
        this.id = id;
        this.version = version;
        this.bemId = bemId.trim();
        this.valorAquisicao = valorAquisicao.setScale(2, RoundingMode.HALF_UP);
        this.valorResidual = valorResidual.setScale(2, RoundingMode.HALF_UP);
        this.vidaUtilMeses = vidaUtilMeses;
        this.inicioDepreciacao = inicioDepreciacao;
    }

    /** Taxa mensal linear = (valorAquisicao - valorResidual) / vidaUtilMeses */
    public BigDecimal taxaMensal() {
        return valorAquisicao.subtract(valorResidual)
                .divide(BigDecimal.valueOf(vidaUtilMeses), 2, RoundingMode.HALF_UP);
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getBemId() { return bemId; }
    public BigDecimal getValorAquisicao() { return valorAquisicao; }
    public BigDecimal getValorResidual() { return valorResidual; }
    public int getVidaUtilMeses() { return vidaUtilMeses; }
    public YearMonth getInicioDepreciacao() { return inicioDepreciacao; }
}
