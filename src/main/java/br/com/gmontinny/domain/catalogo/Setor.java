package br.com.gmontinny.domain.catalogo;

public class Setor {

    private final Long id;
    private final int version;
    private String descricao;
    private Long secretariaId;

    public Setor(String descricao) { this(null, 0, descricao, null); }

    public Setor(String descricao, Long secretariaId) { this(null, 0, descricao, secretariaId); }

    public Setor(Long id, int version, String descricao) { this(id, version, descricao, null); }

    public Setor(Long id, int version, String descricao, Long secretariaId) {
        if (id != null && id <= 0) throw new IllegalArgumentException("id inválido");
        if (version < 0) throw new IllegalArgumentException("version inválido");
        if (secretariaId != null && secretariaId <= 0) throw new IllegalArgumentException("secretariaId inválido");
        this.id = id;
        this.version = version;
        this.descricao = validar(descricao);
        this.secretariaId = secretariaId;
    }

    public void alterarDescricao(String descricao) { this.descricao = validar(descricao); }

    public void alterar(String descricao, Long secretariaId) {
        if (secretariaId != null && secretariaId <= 0) throw new IllegalArgumentException("secretariaId inválido");
        this.descricao = validar(descricao);
        this.secretariaId = secretariaId;
    }

    private static String validar(String d) {
        String t = d == null ? "" : d.trim();
        if (t.isBlank()) throw new IllegalArgumentException("descrição inválida");
        if (t.length() > 255) throw new IllegalArgumentException("descrição muito longa");
        return t;
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getDescricao() { return descricao; }
    public Long getSecretariaId() { return secretariaId; }
}
