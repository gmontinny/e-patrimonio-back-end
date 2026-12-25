package br.com.gmontinny.domain.catalogo;

public class Secretaria {

    private final Long id;
    private final int version;
    private String descricao;

    public Secretaria(String descricao) { this(null, 0, descricao); }

    public Secretaria(Long id, int version, String descricao) {
        if (id != null && id <= 0) throw new IllegalArgumentException("id inválido");
        if (version < 0) throw new IllegalArgumentException("version inválido");
        this.id = id;
        this.version = version;
        this.descricao = validar(descricao);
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
}
