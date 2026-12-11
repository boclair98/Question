package com.example.interview.room;

record Actor(String accountId, String ownerId) {
    boolean account() { return accountId != null; }
    String requireAccount() {
        if (!account()) throw ApiException.unauthorized();
        return accountId;
    }
}
