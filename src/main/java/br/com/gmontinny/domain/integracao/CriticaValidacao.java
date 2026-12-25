package br.com.gmontinny.domain.integracao;

public class CriticaValidacao {

    public enum Severidade { ERRO, AVISO }

    private final String campo;
    private final String mensagem;
    private final Severidade severidade;
    private final String linkCorrecao;  // URI HATEOAS apontando ao recurso a corrigir

    public CriticaValidacao(String campo, String mensagem, Severidade severidade, String linkCorrecao) {
        if (mensagem == null || mensagem.isBlank()) throw new IllegalArgumentException("mensagem obrigatória");
        if (severidade == null) throw new IllegalArgumentException("severidade obrigatória");
        this.campo = campo;
        this.mensagem = mensagem.trim();
        this.severidade = severidade;
        this.linkCorrecao = linkCorrecao;
    }

    public String getCampo() { return campo; }
    public String getMensagem() { return mensagem; }
    public Severidade getSeveridade() { return severidade; }
    public String getLinkCorrecao() { return linkCorrecao; }
}
