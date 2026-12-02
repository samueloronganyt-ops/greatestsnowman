package com.greatestsnowman.account;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.ArrayList;
import java.util.List;

/** Append-only account history for server-issued coin changes. */
public final class Ledger {
    @JsonProperty private List<Entry> entries = new ArrayList<>();

    public Ledger() { }
    public List<Entry> getEntries() { return List.copyOf(entries); }
    void append(long timestamp, String reason, int amount, int balanceAfter) {
        if (amount > 0) entries.add(new Entry(timestamp, reason, amount, balanceAfter));
    }

    public record Entry(long timestamp, String reason, int amount, int balanceAfter) { }
}
