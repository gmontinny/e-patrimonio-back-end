package br.com.gmontinny.application.identity;

/**
 * Porta de envio de e-mail para recuperação segura de senha.
 */
public interface PasswordResetMailPort {

    void sendResetLink(String toEmail, String nomeUsuario, String resetToken);
}
