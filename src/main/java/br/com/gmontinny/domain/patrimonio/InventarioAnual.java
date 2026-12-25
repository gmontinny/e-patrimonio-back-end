package br.com.gmontinny.domain.patrimonio;

import java.time.LocalDate;
import java.util.List;

public class InventarioAnual {

    public enum Situacao { ABERTO, EM_ANDAMENTO, ENCERRADO }

    public enum ResultadoItem { ENCONTRADO, NAO_LOCALIZADO, OUTRO_SETOR, SEM_TOMBAMENTO }

    private final Long id;
    private final int version;
    private final Long unidadeGestoraId;
    private final int exercicio;
    private final String numeroPortaria;
    private Situacao situacao;
    private final LocalDate dataInicio;
    private LocalDate dataEncerramento;

    public InventarioAnual(Long unidadeGestoraId, int exercicio,
                           String numeroPortaria, LocalDate dataInicio) {
        this(null, 0, unidadeGestoraId, exercicio, numeroPortaria,
                Situacao.ABERTO, dataInicio, null);
    }

    public InventarioAnual(Long id, int version, Long unidadeGestoraId, int exercicio,
                           String numeroPortaria, Situacao situacao,
                           LocalDate dataInicio, LocalDate dataEncerramento) {
        if (unidadeGestoraId == null || unidadeGestoraId <= 0)
            throw new IllegalArgumentException("unidade gestora obrigatória");
        if (exercicio < 2000 || exercicio > 2100)
            throw new IllegalArgumentException("exercício inválido");
        if (numeroPortaria == null || numeroPortaria.isBlank())
            throw new IllegalArgumentException("número da portaria obrigatório");
        if (dataInicio == null) throw new IllegalArgumentException("data de início obrigatória");
        this.id = id;
        this.version = version;
        this.unidadeGestoraId = unidadeGestoraId;
        this.exercicio = exercicio;
        this.numeroPortaria = numeroPortaria.trim();
        this.situacao = situacao != null ? situacao : Situacao.ABERTO;
        this.dataInicio = dataInicio;
        this.dataEncerramento = dataEncerramento;
    }

    public void iniciar() {
        if (situacao != Situacao.ABERTO)
            throw new IllegalStateException("inventário não está aberto");
        this.situacao = Situacao.EM_ANDAMENTO;
    }

    public void encerrar(LocalDate dataEncerramento) {
        if (situacao == Situacao.ENCERRADO)
            throw new IllegalStateException("inventário já encerrado");
        if (dataEncerramento == null || dataEncerramento.isBefore(dataInicio))
            throw new IllegalArgumentException("data de encerramento inválida");
        this.situacao = Situacao.ENCERRADO;
        this.dataEncerramento = dataEncerramento;
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public Long getUnidadeGestoraId() { return unidadeGestoraId; }
    public int getExercicio() { return exercicio; }
    public String getNumeroPortaria() { return numeroPortaria; }
    public Situacao getSituacao() { return situacao; }
    public LocalDate getDataInicio() { return dataInicio; }
    public LocalDate getDataEncerramento() { return dataEncerramento; }

    // --- ItemInventario (value object de conferência) ---

    public record ItemInventario(
            Long id,
            Long inventarioId,
            String bemId,
            ResultadoItem resultado,
            String observacao
    ) {
        public ItemInventario {
            if (inventarioId == null || inventarioId <= 0)
                throw new IllegalArgumentException("inventário obrigatório");
            if (bemId == null || bemId.isBlank())
                throw new IllegalArgumentException("bem obrigatório");
            if (resultado == null)
                throw new IllegalArgumentException("resultado obrigatório");
        }
    }
}
