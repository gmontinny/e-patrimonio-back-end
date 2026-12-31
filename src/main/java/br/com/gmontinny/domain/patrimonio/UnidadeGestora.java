package br.com.gmontinny.domain.patrimonio;

public class UnidadeGestora {

    private final Long id;
    private final int version;
    private final Long enteId;
    private String codigo;
    private String nome;

    public UnidadeGestora(Long enteId, String codigo, String nome) {
        this(null, 0, enteId, codigo, nome);
    }

    public UnidadeGestora(Long id, int version, Long enteId, String codigo, String nome) {
        if (enteId == null || enteId <= 0) throw new IllegalArgumentException("ente obrigatório");
        this.id = id;
        this.version = version;
        this.enteId = enteId;
        atualizar(codigo, nome);
    }

    public void atualizar(String codigo, String nome) {
        if (codigo == null || codigo.isBlank()) throw new IllegalArgumentException("código da UG obrigatório");
        if (nome == null || nome.isBlank()) throw new IllegalArgumentException("nome da UG obrigatório");
        this.codigo = codigo.trim();
        this.nome = nome.trim();
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public Long getEnteId() { return enteId; }
    public String getCodigo() { return codigo; }
    public String getNome() { return nome; }
}
