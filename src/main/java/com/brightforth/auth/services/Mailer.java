package com.brightforth.auth.services;

import com.brightforth.auth.utils.MailCredentials;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;

/** Sends mail through SMTP when MAIL_HOST is set. Without it, codes can be printed in the log for development. */
public final class Mailer {
    /** Read through this class's own loader: the sending thread is not an application thread and cannot see the jar's resources. */
    private static final byte[] LOGO = logo();

    private final JavaMailSenderImpl sender;
    private final String from;
    private final boolean logCodes;

    public Mailer(String host, int port, String username, String password, String from, boolean logCodes) {
        String cleanHost = MailCredentials.plain(host);
        String user = MailCredentials.plain(username);
        String cleanFrom = MailCredentials.plain(from);
        this.logCodes = logCodes;
        this.from = cleanFrom != null && !cleanFrom.isBlank() ? cleanFrom
                : user != null && user.contains("@") ? user : "no-reply@brightforth.local";
        if (cleanHost == null || cleanHost.isBlank()) {
            this.sender = null;
            return;
        }
        this.sender = new JavaMailSenderImpl();
        sender.setHost(cleanHost);
        sender.setPort(port);
        sender.setDefaultEncoding("UTF-8");
        if (user != null && !user.isBlank()) {
            sender.setUsername(user);
            sender.setPassword(MailCredentials.password(password, cleanHost));
            sender.getJavaMailProperties().setProperty("mail.smtp.auth", "true");
        }
        sender.getJavaMailProperties().setProperty("mail.smtp.starttls.enable", "true");
    }

    private static byte[] logo() {
        try (var in = Mailer.class.getResourceAsStream("/email-assets/brightforth-logo.png")) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            return null;
        }
    }

    public boolean configured() {
        return sender != null;
    }

    public void send(String to, String subject, Emails.Mail mail) {
        CompletableFuture.runAsync(() -> {
            try {
                MimeMessage message = sender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
                helper.setFrom(from.contains("<") ? new InternetAddress(from) : new InternetAddress(from, "Brightforth", "UTF-8"));
                helper.setTo(to);
                helper.setSubject(subject);
                String hosted = System.getenv("EMAIL_LOGO_URL");
                boolean linked = hosted != null && !hosted.isBlank();
                helper.setText(mail.text(), linked ? mail.html().replace("cid:brightforth-logo", hosted.strip()) : mail.html());
                if (!linked && LOGO != null) {
                    helper.addInline("brightforth-logo", new ByteArrayResource(LOGO), "image/png");
                }
                sender.send(message);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }).exceptionally(e -> {
            report("an email", e);
            return null;
        });
    }

    public void passwordReset(String email, String code) {
        if (sender == null) {
            if (logCodes) System.out.println("PASSWORD RESET CODE for " + email + ": " + code);
            else System.err.println("A password reset was requested but MAIL_HOST is not set");
            return;
        }
        send(email, "Your Brightforth password reset code", Emails.passwordReset(code));
    }

    public void invite(String email, String code) {
        if (sender == null) {
            if (logCodes) System.out.println("PASSWORD RESET CODE for " + email + ": " + code);
            else System.err.println("An invitation was created but MAIL_HOST is not set");
            return;
        }
        send(email, "Your Brightforth account is ready", Emails.invite(code));
    }

    private static void report(String what, Throwable e) {
        String text = String.valueOf(e);
        System.err.println("Could not send " + what + ": " + text);
        if (text.contains("535") || text.contains("AuthenticationFailed") || text.contains("Username and Password not accepted")) {
            System.err.println("The mail server refused the sign-in. For Gmail, MAIL_USERNAME is the full address and MAIL_PASSWORD is a 16 letter app password."
                    + " Quotes and spaces around it are fine.");
        }
    }
}
