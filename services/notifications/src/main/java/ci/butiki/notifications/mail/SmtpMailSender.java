package ci.butiki.notifications.mail;

import ci.butiki.notifications.SendResult;
import org.springframework.mail.MailException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/** Envoi par SMTP. En développement, Mailpit reçoit tout : http://localhost:8025. */
class SmtpMailSender implements MailSender {

    static final String PROVIDER = "smtp";

    private final JavaMailSender smtp;
    private final String from;

    SmtpMailSender(JavaMailSender smtp, String from) {
        this.smtp = smtp;
        this.from = from;
    }

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public SendResult send(MailMessage message) {
        var mail = new SimpleMailMessage();
        mail.setFrom(from);
        mail.setTo(message.to());
        mail.setSubject(message.subject());
        mail.setText(message.body());
        try {
            smtp.send(mail);
            return SendResult.sent(null);
        } catch (MailParseException e) {
            // Adresse mal formée : inutile de réessayer.
            return SendResult.permanentFailure("mail-invalid");
        } catch (MailException e) {
            return SendResult.transientFailure("smtp-" + e.getClass().getSimpleName());
        }
    }
}
