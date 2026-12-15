package com.brightforth.auth.user;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("users")
public class User {
    @Id public String id;
    @Indexed(unique = true) public String email;
    @Indexed(unique = true) public String phone;
    public String name;
    public String passwordHash;
    public String role = "USER";
    /** NONE, PENDING, VERIFIED, REJECTED */
    public String kycStatus = "NONE";
    public String idType;
    @Indexed(unique = true, sparse = true) public String idHash;
    public String documentUrl;
    public String selfieUrl;
    /** NONE, PENDING, APPROVED, REJECTED */
    public String sponsorStatus = "NONE";
    public int failedLogins;
    public Instant lockedUntil;

    public User() {}
}
