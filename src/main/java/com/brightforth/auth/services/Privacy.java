package com.brightforth.auth.services;

import com.brightforth.auth.models.User;
import jakarta.annotation.PreDestroy;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Account deletion under the Kenya Data Protection Act. After the grace period the account is anonymised.
 * For people whose identity was verified, the identity record is kept for the retention period the admin has set,
 * because anti-money-laundering law requires it, and is destroyed after that.
 */
@Component
public class Privacy {
    private final MongoTemplate mongo;
    private final Settings settings;
    private final KycFiles files;
    private final Sessions sessions;
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "privacy-jobs");
        t.setDaemon(true);
        return t;
    });

    public Privacy(MongoTemplate mongo, Settings settings, KycFiles files) {
        this.mongo = mongo; this.settings = settings; this.files = files;
        this.sessions = new Sessions(mongo);
        timer.scheduleWithFixedDelay(() -> {
            try {
                runDue();
            } catch (RuntimeException e) {
                System.err.println("Privacy job failed, will retry in an hour: " + e);
            }
        }, 1, 60, TimeUnit.MINUTES);
    }

    @PreDestroy
    public void stop() {
        timer.shutdownNow();
    }

    public synchronized int runDue() {
        Date now = new Date();
        int done = 0;
        for (User u : mongo.find(Query.query(Criteria.where("deleteAt").lte(now)), User.class)) {
            erase(u);
            done++;
        }
        for (Document r : mongo.find(Query.query(Criteria.where("until").lte(now)), Document.class, "retained_records")) {
            files.deleteAllOf(String.valueOf(r.get("_id")));
            mongo.remove(Query.query(Criteria.where("_id").is(r.get("_id"))), "retained_records");
        }
        return done;
    }

    public void erase(User u) {
        int years = settings.number("privacy.kyc-retention-years");
        if ("VERIFIED".equals(u.kycStatus) && years > 0) {
            mongo.upsert(Query.query(Criteria.where("_id").is(u.id)), new Update()
                    .set("name", u.name).set("idType", u.idType).set("idHash", u.idHash)
                    .set("documentUrl", u.documentUrl).set("selfieUrl", u.selfieUrl)
                    .set("until", Date.from(Instant.now().atZone(ZoneOffset.UTC).plusYears(years).toInstant())), "retained_records");
        } else {
            files.deleteAllOf(u.id);
        }
        Update up = new Update()
                .set("name", "Deleted user").set("email", "deleted-" + u.id + "@deleted.invalid").set("phone", "deleted:" + u.id)
                .set("passwordHash", UUID.randomUUID().toString()).set("role", "USER").set("status", "DEACTIVATED")
                .set("kycStatus", "NONE").set("sponsorStatus", "NONE").set("totpEnabled", false)
                .set("emailVerified", false).set("phoneVerified", false);
        for (String f : List.of("firstName", "middleName", "lastName", "username", "country", "address1", "address2", "city", "region",
                "postalCode", "dateOfBirth", "idType", "idHash", "documentUrl", "selfieUrl", "socialIds", "totpSecret", "totpPending",
                "backupCodes", "otpChannel", "statusReason", "suspendedUntil", "deleteAt")) up.unset(f);
        mongo.updateFirst(Query.query(Criteria.where("_id").is(u.id)), up, User.class);
        sessions.endAll(u.id);
        for (String c : List.of("passkeys", "known_devices", "push_tokens")) mongo.remove(Query.query(Criteria.where("userId").is(u.id)), c);
    }
}
