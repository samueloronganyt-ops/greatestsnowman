package com.greatestsnowman.server;

/** Server tuning for the Triple Snowball volley and its projectile budget. */
public final class PowerUpConfig {
    public static final int TRIPLE_SNOWBALL_THROWS = 6;
    public static final long TRIPLE_SNOWBALL_DURATION_MILLIS = 12_000;
    public static final double TRIPLE_SNOWBALL_SPREAD_RADIANS = Math.toRadians(8);
    public static final double TRIPLE_SNOWBALL_DAMAGE_MULTIPLIER = 0.65;
    public static final int MAX_NORMAL_PROJECTILES_PER_PLAYER = 3;
    public static final int MAX_TRIPLE_PROJECTILES_PER_PLAYER = 9;

    private PowerUpConfig() { }
}
