package com.brightforth.auth.services;

import com.brightforth.auth.models.User;
import com.mongodb.client.model.IndexOptions;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/** One-time codes by email or SMS: 10 minutes, five tries, single use, at most one message a minute. */
@Component
public class Otp {
    private static final String COLLECTION = "otp_codes";
    private static final SecureRandom RANDOM = new SecureRandom();
    private final MongoTemplate mongo;
    private final Settings settings;
    private final Mailer mailer;
    private final boolean logCodes;
    private final String smsKey, smsUsername, smsSender;
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(10);

    public Otp(MongoTemplate mongo, Settings settings,
               @Value("${mail.host:}") String mailHost, @Value("${mail.port:587}") int mailPort,
               @Value("${mail.username:}") String mailUser, @Value("${mail.password:}") String mailPassword,
               @Value("${mail.from:no-reply@brightforth.local}") String mailFrom,
               @Value("${mail.log-codes:false}") boolean logCodes,
               @Value("${sms.api-key:}") String smsKey, @Value("${sms.username:sandbox}") String smsUsername,
               @Value("${sms.sender-id:}") String smsSender) {
        this.mongo = mongo;
        this.settings = settings;
        this.mailer = new Mailer(mailHost, mailPort, mailUser, mailPassword, mailFrom, logCodes);
        this.logCodes = logCodes;
        this.smsKey = smsKey; this.smsUsername = smsUsername; this.smsSender = smsSender;
        mongo.getCollection(COLLECTION).createIndex(new Document("expiresAt", 1),
                new IndexOptions().expireAfter(0L, TimeUnit.SECONDS));
    }

    /** The user's own choice, else the admin's default. SMS only goes to a phone number they have verified. */
    public String channel(User u) {
        String c = u.otpChannel != null ? u.otpChannel : settings.text("otp.default-channel");
        return "SMS".equals(c) && u.phoneVerified ? "SMS" : "EMAIL";
    }

    /** Sends a code for this purpose and returns the channel used. */
    public String send(User u, String purpose, String channel) {
        String id = u.id + ":" + purpose;
        String dest = "SMS".equals(channel) ? u.phone : u.email;
        Document existing = mongo.findById(id, Document.class, COLLECTION);
        if (existing != null && dest.equals(existing.getString("dest")) && existing.getInteger("tries", 0) < 5
                && existing.getDate("sentAt").toInstant().plusSeconds(60).isAfter(Instant.now())) return channel;
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        mongo.upsert(Query.query(Criteria.where("_id").is(id)),
                new Update().set("code", bcrypt.encode(code)).set("tries", 0).set("dest", dest).set("sentAt", new Date())
                        .set("expiresAt", Date.from(Instant.now().plus(Duration.ofMinutes(10)))), COLLECTION);
        deliver(channel, dest, "Your Brightforth code", "Your Brightforth code is " + code + ". It works for 10 minutes. Do not share it.", code);
        return channel;
    }

    /** True exactly once for the right code, and only while it still belongs to the same address. */
    public boolean redeem(User u, String purpose, String code, String dest) {
        String id = u.id + ":" + purpose;
        Document d = mongo.findAndModify(Query.query(Criteria.where("_id").is(id)
                        .and("tries").lt(5).and("expiresAt").gt(new Date())),
                new Update().inc("tries", 1), Document.class, COLLECTION);
        if (d == null || code == null || !bcrypt.matches(code, d.getString("code"))) return false;
        if (dest != null && !dest.equals(d.getString("dest"))) return false;
        return mongo.remove(Query.query(Criteria.where("_id").is(id).and("code").is(d.getString("code"))), COLLECTION)
                .getDeletedCount() == 1;
    }

    /** A password reset code by SMS. */
    public void text(String phone, String code) {
        deliver("SMS", phone, "", "Your Brightforth password reset code is " + code + ". It works for 15 minutes. Do not share it.", code);
    }

    /** A message without a code that needs no action, such as a changed username. */
    public void notice(User u, String subject, String text) {
        if (u.email != null) deliver("EMAIL", u.email, subject, text, null);
    }

    /** A security alert. Its button, Secure my account, takes the person to the app. */
    public void alert(User u, String subject, String text) {
        if (u.email != null) deliverMail(u.email, subject, Emails.alert(subject, text));
    }

    /** The alert for a sign-in from a device the account has not been used from before: what device, from where, and when. */
    public void signInAlert(User u, String agent, String address) {
        if (u.email != null) deliverMail(u.email, "New sign-in to your Brightforth account", Emails.signIn(agent, address, Instant.now()));
    }

    private void deliverMail(String dest, String subject, Emails.Mail mail) {
        if (mailer.configured()) mailer.send(dest, subject, mail);
        else System.out.println("NOTICE for " + dest + ": " + subject);
    }

    private void deliver(String channel, String dest, String subject, String text, String code) {
        if ("SMS".equals(channel) && !smsKey.isBlank()) { sms(dest, text); return; }
        if ("EMAIL".equals(channel) && mailer.configured()) { mailer.send(dest, subject, code == null ? Emails.notice(subject, text) : Emails.code(code, 10)); return; }
        if (code == null) System.out.println("NOTICE for " + dest + ": " + subject);
        else if (logCodes) System.out.println("OTP CODE for " + dest + ": " + code);
        else System.err.println("A code was requested by " + channel + " but no provider is configured");
    }

    private void sms(String to, String text) {
        String host = "sandbox".equals(smsUsername) ? "https://api.sandbox.africastalking.com" : "https://api.africastalking.com";
        String form = "username=" + enc(smsUsername) + "&to=" + enc(to) + "&message=" + enc(text)
                + (smsSender.isBlank() ? "" : "&from=" + enc(smsSender));
        HttpRequest req = HttpRequest.newBuilder(URI.create(host + "/version1/messaging")).timeout(Duration.ofSeconds(20))
                .header("apiKey", smsKey).header("Accept", "application/json")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
                .sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .whenComplete((r, e) -> {
                    if (e != null) System.err.println("Could not send an SMS: " + e);
                    else if (r.statusCode() >= 300) System.err.println("Africa's Talking answered " + r.statusCode() + ": " + r.body());
                });
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
