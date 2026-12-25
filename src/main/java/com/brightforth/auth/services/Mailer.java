package com.brightforth.auth.services;

import com.brightforth.auth.utils.MailCredentials;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;

/**
 * Sends mail through SMTP when MAIL_HOST is set. Without it, codes can be printed in the log for development.
 *
 * Sending never holds up the person who asked for the mail. Every message goes to one shared pool of mail threads (4 at a
 * time, up to 1000 waiting), the connection has time limits so a slow server cannot tie a thread up for long, a message
 * that fails for a passing reason is tried once more, and the first connection is opened while the service starts, so
 * the first code a person asks for is not slower than the rest.
 */
public final class Mailer {
    private static final ThreadPoolExecutor POOL = pool();
    private static final AtomicBoolean WARMED = new AtomicBoolean();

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
        sender.getJavaMailProperties().setProperty("mail.smtp.connectiontimeout", "8000");
        sender.getJavaMailProperties().setProperty("mail.smtp.timeout", "15000");
        sender.getJavaMailProperties().setProperty("mail.smtp.writetimeout", "15000");
        if (WARMED.compareAndSet(false, true)) POOL.execute(() -> warm(sender));
    }

    private static ThreadPoolExecutor pool() {
        AtomicInteger count = new AtomicInteger();
        ThreadPoolExecutor made = new ThreadPoolExecutor(4, 4, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(1000), task -> {
            Thread thread = new Thread(task, "mail-" + count.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        made.allowCoreThreadTimeOut(true);
        return made;
    }

    /** Opens one connection ahead of time, so the mail classes are loaded and the server's name is already looked up. */
    private static void warm(JavaMailSenderImpl sender) {
        try {
            sender.createMimeMessage();
            sender.testConnection();
        } catch (Exception e) {
            System.err.println("The mail server could not be reached when the service started: " + e.getMessage());
        }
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
        if (sender == null) {
            System.err.println("Could not send an email: MAIL_HOST is not set");
            return;
        }
        try {
            POOL.execute(() -> deliver(to, subject, mail));
        } catch (RejectedExecutionException e) {
            System.err.println("Could not send an email: too many are waiting to be sent");
        }
    }

    private void deliver(String to, String subject, Emails.Mail mail) {
        for (int attempt = 1; ; attempt++) {
            try {
                sender.send(build(to, subject, mail));
                return;
            } catch (Exception e) {
                if (attempt >= 2 || !(e instanceof MailSendException)) {
                    report("an email", e);
                    return;
                }
                try {
                    Thread.sleep(700);
                } catch (InterruptedException stop) {
                    Thread.currentThread().interrupt();
                    report("an email", e);
                    return;
                }
            }
        }
    }

    private MimeMessage build(String to, String subject, Emails.Mail mail) throws Exception {
        MimeMessage message = sender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        helper.setFrom(from.contains("<") ? new InternetAddress(from) : new InternetAddress(from, "Brightforth", "UTF-8"));
        helper.setTo(to);
        helper.setSubject(subject);
        String link = logoLink();
        helper.setText(mail.text(), link != null ? mail.html().replace("cid:brightforth-logo", link) : mail.html());
        if (link == null && LOGO != null) {
            helper.addInline("brightforth-logo", new ByteArrayResource(LOGO), "image/png");
        }
        return message;
    }

    /**
     * Where the logo is linked from, or null when it travels inside the email. EMAIL_LOGO_URL is used as written when it is set,
     * and the word embed turns linking off. Otherwise the logo is linked from this service when AUTH_PUBLIC_URL is an address
     * a mail reader can reach, which keeps Gmail from showing an attachment chip.
     */
    private static String logoLink() {
        String set = EnvFile.get("EMAIL_LOGO_URL");
        if (set != null && !set.isBlank()) return set.strip().equalsIgnoreCase("embed") ? null : set.strip();
        if (LOGO == null) return null;
        String base = EmailPictureLinks.base(EnvFile.get("AUTH_PUBLIC_URL"));
        return base == null ? null : EmailPictureLinks.url(base, "brightforth-logo.png", LOGO);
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
