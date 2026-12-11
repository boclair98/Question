package com.example.interview.room;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {
    private final AccountRepository accounts;
    private final OwnerRepository owners;
    private final IdentityService identity;
    private final CatalogService catalog;
    private final PasswordEncoder passwords;
    private final Clock clock;
    public AccountService(AccountRepository accounts, OwnerRepository owners, IdentityService identity,
            CatalogService catalog, PasswordEncoder passwords, Clock clock) {
        this.accounts = accounts; this.owners = owners; this.identity = identity;
        this.catalog = catalog; this.passwords = passwords; this.clock = clock;
    }
    @Transactional
    public Api.UserView register(Api.RegisterRequest request, Actor guest) {
        if (guest.account()) throw new ApiException(HttpStatus.CONFLICT, "ALREADY_AUTHENTICATED", "이미 로그인되어 있습니다.");
        PracticeOwner original = identity.lockOwner(guest);
        String name = validName(request.name());
        String email = IdentityService.normalizeEmail(request.email());
        if (accounts.existsByEmail(email)) throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "이미 사용 중인 이메일입니다.", Map.of("email", "다른 이메일을 사용해 주세요."), null);
        Account account = new Account();
        account.id = UUID.randomUUID().toString(); account.name = name; account.email = email;
        account.passwordHash = passwords.encode(request.password()); account.createdAt = clock.instant();
        accounts.saveAndFlush(account);
        PracticeOwner primary = new PracticeOwner();
        primary.id = account.id; primary.accountId = account.id;
        primary.createdAt = clock.instant(); primary.lastSeenAt = primary.createdAt;
        owners.save(primary);
        original.accountId = account.id; original.lastSeenAt = clock.instant();
        return IdentityService.view(account);
    }
    @Transactional(readOnly = true)
    public Api.UserView user(Actor actor) { return actor.account() ? IdentityService.view(identity.account(actor)) : null; }
    @Transactional
    public Api.UserView update(Actor actor, Api.AccountRequest request) {
        actor.requireAccount(); identity.lockOwner(actor);
        Account account = identity.account(actor);
        account.name = validName(request.name());
        account.preferredJob = request.preferredJob() == null || request.preferredJob().isBlank() ? null : catalog.job(request.preferredJob()).id;
        return IdentityService.view(account);
    }
    @Transactional
    public long password(Actor actor, Api.PasswordRequest request) {
        actor.requireAccount(); identity.lockOwner(actor);
        Account account = identity.account(actor);
        verify(account, request.currentPassword());
        account.passwordHash = passwords.encode(request.newPassword());
        account.credentialRevision++;
        return account.credentialRevision;
    }
    @Transactional
    public void delete(Actor actor, String password) {
        actor.requireAccount(); identity.lockOwner(actor);
        Account account = identity.account(actor);
        verify(account, password);
        // Database foreign keys cascade only this account's owners, sessions, questions and bookmarks.
        accounts.delete(account);
        accounts.flush();
    }
    private void verify(Account account, String password) {
        if (!passwords.matches(password, account.passwordHash))
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PASSWORD", "현재 비밀번호를 확인해 주세요.");
    }
    private String validName(String name) {
        String trimmed = name.strip();
        if (trimmed.length() < 2 || trimmed.length() > 40) throw ApiException.invalid("name", "이름은 2~40자로 입력해 주세요.");
        return trimmed;
    }
}
