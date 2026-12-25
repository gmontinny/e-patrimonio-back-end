package br.com.gmontinny.domain.catalogo;

public class Subgrupo {

    private final Long id;
    private final int version;
    private String descricao;
    private final Long grupoId;

    public Subgrupo(String descricao) { this(null, 0, descricao, null); }

    public Subgrupo(String descricao, Long grupoId) { this(null, 0, descricao, grupoId); }

    public Subgrupo(Long id, int version, String descricao) { this(id, version, descricao, null); }

    public Subgrupo(Long id, int version, String descricao, Long grupoId) {
        if (id != null && id <= 0) throw new IllegalArgumentException("id inválido");
        if (version < 0) throw new IllegalArgumentException("version inválido");
        if (grupoId != null && grupoId <= 0) throw new IllegalArgumentException("grupoId inválido");
        this.id = id;
        this.version = version;
        this.descricao = validar(descricao);
        this.grupoId = grupoId;
    }

    public void alterarDescricao(String descricao) { this.descricao = validar(descricao); }

    private static String validar(String d) {
        String t = d == null ? "" : d.trim();
        if (t.isBlank()) throw new IllegalArgumentException("descrição inválida");
        if (t.length() > 255) throw new IllegalArgumentException("descrição muito longa");
        return t;
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getDescricao() { return descricao; }
    public Long getGrupoId() { return grupoId; }
}
