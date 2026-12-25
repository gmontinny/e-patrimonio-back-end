package br.com.gmontinny.domain.catalogo;

public class Fornecedor {

    private final Long id;
    private final int version;
    private String razaoSocial;
    private String nomeFantasia;
    private final String cnpj;
    private String email;
    private String telefone;
    private String celular;
    private String contato;
    private String endereco;
    private String bairro;

    public Fornecedor(String razaoSocial, String nomeFantasia, String cnpj,
                      String email, String telefone, String celular,
                      String contato, String endereco, String bairro) {
        this(null, 0, razaoSocial, nomeFantasia, cnpj, email, telefone, celular, contato, endereco, bairro);
    }

    public Fornecedor(Long id, int version, String razaoSocial, String nomeFantasia, String cnpj,
                      String email, String telefone, String celular,
                      String contato, String endereco, String bairro) {
        if (id != null && id <= 0) throw new IllegalArgumentException("id inválido");
        if (version < 0) throw new IllegalArgumentException("version inválido");
        this.id = id;
        this.version = version;
        this.razaoSocial = validarTexto(razaoSocial, "razão social", 150);
        this.nomeFantasia = validarTexto(nomeFantasia, "nome fantasia", 150);
        this.cnpj = validarCnpj(cnpj);
        this.email = validarTexto(email, "email", 150);
        this.telefone = telefone;
        this.celular = celular;
        this.contato = contato;
        this.endereco = validarTexto(endereco, "endereço", 255);
        this.bairro = validarTexto(bairro, "bairro", 100);
    }

    public void atualizar(String razaoSocial, String nomeFantasia, String email,
                          String telefone, String celular, String contato,
                          String endereco, String bairro) {
        this.razaoSocial = validarTexto(razaoSocial, "razão social", 150);
        this.nomeFantasia = validarTexto(nomeFantasia, "nome fantasia", 150);
        this.email = validarTexto(email, "email", 150);
        this.telefone = telefone;
        this.celular = celular;
        this.contato = contato;
        this.endereco = validarTexto(endereco, "endereço", 255);
        this.bairro = validarTexto(bairro, "bairro", 100);
    }

    private static String validarTexto(String v, String campo, int max) {
        String t = v == null ? "" : v.trim();
        if (t.isBlank()) throw new IllegalArgumentException(campo + " obrigatório");
        if (t.length() > max) throw new IllegalArgumentException(campo + " muito longo");
        return t;
    }

    private static String validarCnpj(String cnpj) {
        if (cnpj == null) throw new IllegalArgumentException("CNPJ obrigatório");
        String digits = cnpj.replaceAll("\\D", "");
        if (digits.length() != 14) throw new IllegalArgumentException("CNPJ deve ter 14 dígitos");
        return digits;
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getRazaoSocial() { return razaoSocial; }
    public String getNomeFantasia() { return nomeFantasia; }
    public String getCnpj() { return cnpj; }
    public String getEmail() { return email; }
    public String getTelefone() { return telefone; }
    public String getCelular() { return celular; }
    public String getContato() { return contato; }
    public String getEndereco() { return endereco; }
    public String getBairro() { return bairro; }
}
