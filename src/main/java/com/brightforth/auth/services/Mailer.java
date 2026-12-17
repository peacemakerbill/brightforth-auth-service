package com.brightforth.auth.services;

import java.util.concurrent.CompletableFuture;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** Sends mail through SMTP when MAIL_HOST is set. Without it, codes can be printed in the log for development. */
public final class Mailer {
    private final JavaMailSenderImpl sender;
    private final String from;
    private final boolean logCodes;

    public Mailer(String host, int port, String username, String password, String from, boolean logCodes) {
        this.from = from;
        this.logCodes = logCodes;
        if (host.isBlank()) {
            this.sender = null;
            return;
        }
        this.sender = new JavaMailSenderImpl();
        sender.setHost(host);
        sender.setPort(port);
        if (!username.isBlank()) {
            sender.setUsername(username);
            sender.setPassword(password);
            sender.getJavaMailProperties().setProperty("mail.smtp.auth", "true");
        }
        sender.getJavaMailProperties().setProperty("mail.smtp.starttls.enable", "true");
    }

    public boolean configured() {
        return sender != null;
    }

    public void send(String to, String subject, String text) {
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(from);
        m.setTo(to);
        m.setSubject(subject);
        m.setText(text);
        CompletableFuture.runAsync(() -> sender.send(m)).exceptionally(e -> {
            System.err.println("Could not send an email: " + e);
            return null;
        });
    }

    public void passwordReset(String email, String code) {
        if (sender == null) {
            if (logCodes) System.out.println("PASSWORD RESET CODE for " + email + ": " + code);
            else System.err.println("A password reset was requested but MAIL_HOST is not set");
            return;
        }
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(from);
        m.setTo(email);
        m.setSubject("Your Brightforth password reset code");
        m.setText("Your code is " + code + ". It works for 15 minutes.\n\nIf you did not ask for this, you can ignore this email.");
        CompletableFuture.runAsync(() -> sender.send(m)).exceptionally(e -> {
            System.err.println("Could not send a password reset email: " + e);
            return null;
        });
    }
}
