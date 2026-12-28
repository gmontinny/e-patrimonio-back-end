package br.com.gmontinny.application.relatorio;

public record RelatorioGerado(
        byte[] conteudo,
        String nomeArquivo,
        FormatoRelatorio formato,
        String codigoVerificacao
) {}
