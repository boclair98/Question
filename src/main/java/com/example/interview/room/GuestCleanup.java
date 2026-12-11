package com.example.interview.room;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class GuestCleanup {
    private final OwnerRepository owners;
    private final Clock clock;
    private final int days;
    public GuestCleanup(OwnerRepository owners, Clock clock, @Value("${app.guest-retention-days:7}") int days) {
        this.owners = owners; this.clock = clock; this.days = Math.max(1, days);
    }
    @Scheduled(fixedDelayString = "${app.guest-cleanup-delay-ms:3600000}", initialDelayString = "${app.guest-cleanup-delay-ms:3600000}")
    @Transactional
    public void removeExpiredGuests() {
        var cutoff = clock.instant().minus(days, ChronoUnit.DAYS);
        for (String id : owners.expiredGuestIds(cutoff)) {
            owners.lockById(id).ifPresent(owner -> {
                if (owner.accountId == null && owner.lastSeenAt.isBefore(cutoff)) owners.delete(owner);
            });
        }
    }
}
