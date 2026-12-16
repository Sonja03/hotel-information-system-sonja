package org.unibl.etf.blueStars.services.guestmail;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.unibl.etf.blueStars.models.enums.GuestEmailChannel;
import org.unibl.etf.blueStars.models.enums.GuestEmailStatus;
import software.amazon.awssdk.services.ses.SesClient;

import java.util.Locale;

/**
 * Chooses the delivery channel from {@code bluestars.guest-mail.mode}:
 * <ul>
 *     <li>{@code log} (default) keeps the message in the database and the server log without sending it;</li>
 *     <li>{@code smtp} sends through {@code spring.mail.*} (for example a local test SMTP server);</li>
 *     <li>{@code ses} sends through Amazon SES when {@code ses.enabled=true}.</li>
 * </ul>
 */
@Slf4j
@Service
public class ConfiguredGuestMailSender implements GuestMailSender {
    private final String mode;
    private final String fromAddress;
    private final ObjectProvider<JavaMailSender> smtp;
    private final ObjectProvider<SesClient> ses;

    public ConfiguredGuestMailSender(
            @Value("${bluestars.guest-mail.mode:log}") String mode,
            @Value("${bluestars.guest-mail.from:${email.sender:}}") String fromAddress,
            ObjectProvider<JavaMailSender> smtp,
            ObjectProvider<SesClient> ses
    ) {
        this.mode = mode == null ? "log" : mode.trim().toLowerCase(Locale.ROOT);
        this.fromAddress = fromAddress == null || fromAddress.isBlank() ? "no-reply@bluestars.local" : fromAddress.trim();
        this.smtp = smtp;
        this.ses = ses;
    }

    @Override
    public Delivery send(String recipient, String subject, String body) {
        return switch (mode) {
            case "smtp" -> sendSmtp(recipient, subject, body);
            case "ses" -> sendSes(recipient, subject, body);
            default -> {
                log.info("Guest e-mail kept locally (mode=log) for {}: {}", recipient, subject);
                yield new Delivery(GuestEmailChannel.LOG, GuestEmailStatus.LOGGED, null);
            }
        };
    }

    private Delivery sendSmtp(String recipient, String subject, String body) {
        JavaMailSender sender = smtp.getIfAvailable();
        if (sender == null) {
            return new Delivery(GuestEmailChannel.SMTP, GuestEmailStatus.FAILED, "SMTP server is not configured.");
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(recipient);
            message.setSubject(subject);
            message.setText(body);
            sender.send(message);
            return new Delivery(GuestEmailChannel.SMTP, GuestEmailStatus.SENT, null);
        } catch (RuntimeException ex) {
            log.warn("Guest e-mail to {} failed over SMTP: {}", recipient, ex.getMessage());
            return new Delivery(GuestEmailChannel.SMTP, GuestEmailStatus.FAILED, shorten(ex.getMessage()));
        }
    }

    private Delivery sendSes(String recipient, String subject, String body) {
        SesClient client = ses.getIfAvailable();
        if (client == null) {
            return new Delivery(GuestEmailChannel.SES, GuestEmailStatus.FAILED, "Amazon SES is not enabled.");
        }
        try {
            client.sendEmail(request -> request
                    .destination(destination -> destination.toAddresses(recipient))
                    .message(message -> message
                            .subject(content -> content.data(subject).charset("UTF-8"))
                            .body(content -> content.text(text -> text.data(body).charset("UTF-8"))))
                    .source(fromAddress));
            return new Delivery(GuestEmailChannel.SES, GuestEmailStatus.SENT, null);
        } catch (RuntimeException ex) {
            log.warn("Guest e-mail to {} failed over SES: {}", recipient, ex.getMessage());
            return new Delivery(GuestEmailChannel.SES, GuestEmailStatus.FAILED, shorten(ex.getMessage()));
        }
    }

    private static String shorten(String message) {
        String value = message == null || message.isBlank() ? "Delivery failed." : message;
        return value.length() <= 500 ? value : value.substring(0, 500);
    }
}
