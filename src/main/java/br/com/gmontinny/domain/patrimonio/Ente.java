package br.com.gmontinny.domain.patrimonio;

public class Ente {

    public enum Esfera { FEDERAL, ESTADUAL, MUNICIPAL }

    private final Long id;
    private final int version;
    private final String nome;
    private final String uf;
    private final String codigoIbge;
    private final Esfera esfera;
    private final String cnpj;

    public Ente(String nome, String uf, String codigoIbge, Esfera esfera, String cnpj) {
        this(null, 0, nome, uf, codigoIbge, esfera, cnpj);
    }

    public Ente(Long id, int version, String nome, String uf, String codigoIbge,
                Esfera esfera, String cnpj) {
        if (nome == null || nome.isBlank()) throw new IllegalArgumentException("nome do ente obrigatório");
        if (uf == null || uf.length() != 2) throw new IllegalArgumentException("UF deve ter 2 caracteres");
        if (codigoIbge == null || codigoIbge.isBlank()) throw new IllegalArgumentException("código IBGE obrigatório");
        if (esfera == null) throw new IllegalArgumentException("esfera obrigatória");
        if (cnpj == null || cnpj.isBlank()) throw new IllegalArgumentException("CNPJ obrigatório");
        this.id = id;
        this.version = version;
        this.nome = nome.trim();
        this.uf = uf.toUpperCase().trim();
        this.codigoIbge = codigoIbge.trim();
        this.esfera = esfera;
        this.cnpj = cnpj.trim();
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getNome() { return nome; }
    public String getUf() { return uf; }
    public String getCodigoIbge() { return codigoIbge; }
    public Esfera getEsfera() { return esfera; }
    public String getCnpj() { return cnpj; }
}
