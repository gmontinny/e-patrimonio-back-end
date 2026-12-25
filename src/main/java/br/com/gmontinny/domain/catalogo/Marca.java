package br.com.gmontinny.domain.catalogo;

public class Marca {

    private final Long id;
    private final int version;
    private String descricao;

    public Marca(String descricao) {
        this(null, 0, descricao);
    }

    public Marca(Long id, int version, String descricao) {
        if (id != null && id <= 0) throw new IllegalArgumentException("id inválido");
        if (version < 0) throw new IllegalArgumentException("version inválido");
        this.id = id;
        this.version = version;
        this.descricao = validar(descricao);
    }

    public void alterarDescricao(String descricao) { this.descricao = validar(descricao); }

    private static String validar(String descricao) {
        String trimmed = descricao == null ? "" : descricao.trim();
        if (trimmed.isBlank()) throw new IllegalArgumentException("descrição inválida");
        if (trimmed.length() > 255) throw new IllegalArgumentException("descrição muito longa");
        return trimmed;
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getDescricao() { return descricao; }
}
