package br.com.gmontinny.infrastructure.mail;

import br.com.gmontinny.application.identity.PasswordResetMailPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class SmtpPasswordResetMailAdapter implements PasswordResetMailPort {

    private static final Logger log = LoggerFactory.getLogger(SmtpPasswordResetMailAdapter.class);

    private final JavaMailSender mailSender;
    private final String mailHost;
    private final String fromAddress;
    private final String resetUrlBase;

    public SmtpPasswordResetMailAdapter(
            @Autowired(required = false) JavaMailSender mailSender,
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${app.mail.from:no-reply@epatrimonio.local}") String fromAddress,
            @Value("${app.mail.reset-url-base:http://localhost:4200/reset-password}") String resetUrlBase) {
        this.mailSender = mailSender;
        this.mailHost = mailHost;
        this.fromAddress = fromAddress;
        this.resetUrlBase = resetUrlBase;
    }

    @Override
    public void sendResetLink(String toEmail, String nomeUsuario, String resetToken) {
        String link = resetUrlBase + "?token=" + resetToken;
        if (mailSender == null || mailHost == null || mailHost.isBlank()) {
            log.info("[SMTP desabilitado em dev] Solicitação de recuperação de senha processada para e-mail mascarado '{}'.",
                    maskEmail(toEmail));
            return;
        }
        try {
            var msg = new SimpleMailMessage();
            msg.setFrom(fromAddress);
            msg.setTo(toEmail);
            msg.setSubject("e-Patrimônio — Recuperação de Senha");
            msg.setText("""
                    Olá %s,

                    Recebemos uma solicitação de redefinição de senha para sua conta no e-Patrimônio.
                    Utilize o link abaixo em até 15 minutos (uso único):

                    %s

                    Se você não solicitou esta alteração, ignore este e-mail.
                    """.formatted(nomeUsuario != null ? nomeUsuario : "usuário", link));
            mailSender.send(msg);
        } catch (Exception e) {
            log.warn("Falha ao enviar e-mail SMTP de recuperação de senha: {}", e.getMessage());
        }
    }

    private static String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "***";
        int idx = email.indexOf('@');
        return (idx > 2 ? email.substring(0, 2) : "*") + "***" + email.substring(idx);
    }
}
