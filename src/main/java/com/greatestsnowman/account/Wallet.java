package com.greatestsnowman.account;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Server-owned Snowman Coin totals. */
public final class Wallet {
    @JsonProperty private int balance;
    @JsonProperty private int lifetimeEarned;
    @JsonProperty private int lifetimeSpent;

    public Wallet() { }
    public int getBalance() { return balance; }
    public int getLifetimeEarned() { return lifetimeEarned; }
    public int getLifetimeSpent() { return lifetimeSpent; }
    void credit(int amount) {
        if (amount <= 0) return;
        balance = Math.addExact(balance, amount);
        lifetimeEarned = Math.addExact(lifetimeEarned, amount);
    }
}
