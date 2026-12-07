package ci.butiki.identity.mail;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/** Envoi par SMTP. En développement, Mailpit reçoit tout : http://localhost:8025. */
class SmtpMailSender implements MailSender {

    private final JavaMailSender smtp;
    private final String from;

    SmtpMailSender(JavaMailSender smtp, String from) {
        this.smtp = smtp;
        this.from = from;
    }

    @Override
    public void send(String to, String subject, String text) {
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        smtp.send(message);
    }
}
