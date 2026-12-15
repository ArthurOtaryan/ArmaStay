package com.armastay.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.armastay.utils.LogPrivacy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Data
@Entity
@Table(name = "users")
public class User implements UserDetails {

    private static final Logger logger = LoggerFactory.getLogger(User.class);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Email is required")
    @Column(unique = true)
    private String email;

    @NotBlank(message = "First name is required")
    private String firstName;

    @NotBlank(message = "Last name is required")
    private String lastName;

    @NotBlank(message = "Country code is required")
    @Pattern(regexp = "^\\+[0-9]{1,4}$", message = "Invalid country code format")
    @Column(name = "country_code")
    private String countryCode;

    @NotBlank(message = "Phone Number is required")
    @Pattern(regexp = "^[0-9]{8,15}$", message = "Invalid phone number format")
    @Column(name = "phone_number")
    private String phoneNumber;

    @Column(name = "full_phone_number")
    private String fullPhoneNumber; // Хранит полный номер в формате +37412345678

    @PrePersist
    @PreUpdate
    public void updateFullPhoneNumber() {
        if (id == null && createdAt == null) {
            createdAt = java.time.LocalDateTime.now();
        }
        if (countryCode != null && phoneNumber != null) {
            this.fullPhoneNumber = countryCode + phoneNumber;
        }
    }

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @ToString.Exclude
    @NotBlank(message = "Password is required")
    private String password;

    private String role;

    @Column(name = "token_version", nullable = false)
    private int tokenVersion;

    @Column(name = "profile_photo_url")
    private String profilePhotoUrl;

    @Getter(onMethod_ = @JsonIgnore)
    @Column(name = "profile_photo_public_id")
    private String profilePhotoPublicId;

    @OneToMany(mappedBy = "user", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private List<Booking> bookings = new ArrayList<>();

    @OneToMany(mappedBy = "owner", fetch = FetchType.LAZY)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private List<Room> ownedRooms = new ArrayList<>();

    /** When the account was made; null for accounts older than V39 (unknown, never treated as new). */
    @Column(name = "created_at", updatable = false)
    @EqualsAndHashCode.Exclude
    private java.time.LocalDateTime createdAt;

    @Transient
    private String captchaToken;

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        logger.debug("Getting authorities for user: {}, role: {}", LogPrivacy.maskEmail(email), role);
        return List.of(new SimpleGrantedAuthority(role));
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
