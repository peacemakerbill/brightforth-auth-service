package com.brightforth.auth.models;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("users")
public class User {
    @Id public String id;
    @Indexed(unique = true) public String email;
    @Indexed(unique = true) public String phone;
    public String name;
    public String firstName;
    public String middleName;
    public String lastName;
    @Indexed(unique = true, sparse = true) public String username;
    /** When the person last picked a new username themselves. */
    public java.util.Date usernameChangedAt;
    /** Parts of the public profile the person has switched off: email, phone or location. Empty means everything shows. */
    public java.util.List<String> hidden;
    /** ISO 3166 alpha-2, for example KE */
    public String country;
    public String address1;
    public String address2;
    /** City or town */
    public String city;
    /** County, state or province */
    public String region;
    public String postalCode;
    /** yyyy-MM-dd */
    public String dateOfBirth;
    public String passwordHash;
    public String role = "USER";
    /** ACTIVE (or null), DEACTIVATED, SUSPENDED, BANNED, ARCHIVED */
    public String status;
    public String statusReason;
    /** "provider:id" for each linked Google, Facebook, GitHub or Apple account */
    public java.util.List<String> socialIds;
    /** Set when the person has asked for their account to be deleted. */
    public java.util.Date deleteAt;
    public boolean emailVerified;
    /** True for people who signed up with a password and must open the activation link. */
    public boolean activationRequired;
    public boolean phoneVerified;
    /** EMAIL or SMS. Null means the admin's default. */
    public String otpChannel;
    public boolean loginCode;
    public boolean totpEnabled;
    public String totpSecret;
    public String totpPending;
    public long totpLastStep;
    public java.util.List<String> backupCodes;
    public java.util.Date suspendedUntil;
    /** NONE, PENDING, VERIFIED, REJECTED */
    public String kycStatus = "NONE";
    public String idType;
    @Indexed(unique = true, sparse = true) public String idHash;
    public String documentUrl;
    public String selfieUrl;
    /** NONE, PENDING, APPROVED, REJECTED */
    public String sponsorStatus = "NONE";

    public User() {}
}
