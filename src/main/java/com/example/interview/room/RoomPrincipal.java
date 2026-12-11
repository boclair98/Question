package com.example.interview.room;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** The persisted security session contains an account ID, never an account entity or password. */
public final class RoomPrincipal implements UserDetails, CredentialsContainer, Serializable {
    @Serial private static final long serialVersionUID = 1L;
    private final String accountId;
    private final long credentialRevision;
    private String passwordHash;
    RoomPrincipal(String id, String passwordHash, long credentialRevision) {
        this.accountId = id; this.passwordHash = passwordHash; this.credentialRevision = credentialRevision;
    }
    String accountId() { return accountId; }
    long credentialRevision() { return credentialRevision; }
    @Override public String getUsername() { return accountId; }
    @Override public String getPassword() { return passwordHash; }
    @Override public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_USER"));
    }
    @Override public void eraseCredentials() { passwordHash = null; }
}
