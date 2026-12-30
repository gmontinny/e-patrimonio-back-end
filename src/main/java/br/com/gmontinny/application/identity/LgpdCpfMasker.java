package br.com.gmontinny.application.identity;

/**
 * Governança LGPD — mascaramento padrão de CPF ({@code ***.456.789-**})
 * para visualizações sem privilégio administrativo completo, mantendo CPF íntegro
 * apenas onde legalmente obrigatório (Termo de Responsabilidade, APLIC/TCE e gestão administrativa).
 */
public final class LgpdCpfMasker {

    private LgpdCpfMasker() {}

    public static String mask(String cpf) {
        if (cpf == null || cpf.isBlank()) return cpf;
        String digits = cpf.replaceAll("\\D", "");
        if (digits.length() == 11) {
            return "***." + digits.substring(3, 6) + "." + digits.substring(6, 9) + "-**";
        }
        if (digits.length() >= 4) {
            return "***" + digits.substring(digits.length() - 4);
        }
        return "***";
    }
}
