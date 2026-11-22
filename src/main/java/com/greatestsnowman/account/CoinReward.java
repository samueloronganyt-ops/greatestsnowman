package com.greatestsnowman.account;

/** Immutable match coin breakdown returned by authoritative settlement. */
public record CoinReward(int kills, int winBonus, int participation, int firstWinOfDay,
                         int total, int newBalance) { }
