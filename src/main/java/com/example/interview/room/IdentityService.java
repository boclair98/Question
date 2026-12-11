package com.example.interview.room;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdentityService {
    static final String GUEST_OWNER = "practice-room.guest-owner";
    private final AccountRepository accounts;
    private final OwnerRepository owners;
    private final Clock clock;
    public IdentityService(AccountRepository accounts, OwnerRepository owners, Clock clock) {
        this.accounts = accounts; this.owners = owners; this.clock = clock;
    }

    @Transactional
    public Actor actor(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof RoomPrincipal principal) {
            Account account = accounts.findById(principal.accountId()).orElse(null);
            if (account == null || account.credentialRevision != principal.credentialRevision()) {
                HttpSession expired = request.getSession(false);
                if (expired != null) expired.invalidate();
                SecurityContextHolder.clearContext();
                throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED", "로그인 정보가 만료되었습니다. 다시 로그인해 주세요.");
            }
            return new Actor(principal.accountId(), principal.accountId());
        }
        HttpSession httpSession = request.getSession(true);
        synchronized (httpSession) {
            String id = (String) httpSession.getAttribute(GUEST_OWNER);
            // Guest activity and guest→account adoption serialize on the same DB row.
            // A stale dirty entity must never write account_id=null over an adopted owner.
            PracticeOwner owner = id == null ? null : owners.lockById(id).orElse(null);
            if (owner == null || owner.accountId != null) {
                owner = new PracticeOwner();
                owner.id = UUID.randomUUID().toString();
                owner.createdAt = clock.instant();
                owner.lastSeenAt = owner.createdAt;
                owners.saveAndFlush(owner);
                httpSession.setAttribute(GUEST_OWNER, owner.id);
            } else if (Duration.between(owner.lastSeenAt, clock.instant()).toMinutes() >= 30) {
                owner.lastSeenAt = clock.instant();
            }
            return new Actor(null, owner.id);
        }
    }

    PracticeOwner lockOwner(Actor actor) {
        PracticeOwner owner = owners.lockById(actor.ownerId()).orElseThrow(ApiException::unauthorized);
        if (actor.account()) {
            if (!Objects.equals(owner.accountId, actor.accountId())) throw ApiException.unauthorized();
        } else if (owner.accountId != null) throw ApiException.unauthorized();
        owner.lastSeenAt = clock.instant();
        return owner;
    }

    Account account(Actor actor) {
        return accounts.findById(actor.requireAccount()).orElseThrow(ApiException::unauthorized);
    }
    static String normalizeEmail(String email) { return email.strip().toLowerCase(Locale.ROOT); }
    static Api.UserView view(Account account) {
        return new Api.UserView(account.id, account.name, account.email, account.preferredJob);
    }

    @Transactional
    public void adoptGuest(Actor beforeLogin, String accountId, long credentialRevision) {
        PracticeOwner primary = owners.lockById(accountId).orElseThrow(ApiException::unauthorized);
        Account account = accounts.findById(accountId).orElseThrow(ApiException::unauthorized);
        if (account.credentialRevision != credentialRevision)
            throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED", "로그인 정보가 변경되었습니다. 다시 로그인해 주세요.");
        if (beforeLogin.account()) return;
        owners.lockById(beforeLogin.ownerId()).ifPresent(guest -> {
            if (guest.accountId == null) {
                guest.accountId = primary.accountId;
                guest.lastSeenAt = clock.instant();
            }
        });
    }
}
