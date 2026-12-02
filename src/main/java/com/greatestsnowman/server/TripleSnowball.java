package com.greatestsnowman.server;

/** One collected pickup becomes the player's timed, six-volley Triple Snowball effect. */
public final class TripleSnowball extends PowerUp {
    private long expiresAtMillis;
    private int throwsRemaining;

    TripleSnowball(double x, double z, String rarity, String spawnId) {
        super(x, z, rarity, spawnId);
    }

    @Override public String getType() { return "TRIPLE_SNOWBALL"; }

    @Override public void applyTo(PlayerState player) {
        player.activateTripleSnowball(this, System.currentTimeMillis());
    }

    void activate(long nowMillis) {
        throwsRemaining = PowerUpConfig.TRIPLE_SNOWBALL_THROWS;
        expiresAtMillis = nowMillis + PowerUpConfig.TRIPLE_SNOWBALL_DURATION_MILLIS;
    }

    @Override public void update(long nowMillis) {
        if (expiresAtMillis > 0 && nowMillis >= expiresAtMillis) throwsRemaining = 0;
    }

    @Override public boolean isExpired(long nowMillis) {
        update(nowMillis);
        return expiresAtMillis == 0 || throwsRemaining <= 0;
    }

    boolean consumeThrow(long nowMillis) {
        update(nowMillis);
        if (isExpired(nowMillis)) return false;
        throwsRemaining--;
        return true;
    }

    public int getThrowsRemaining(long nowMillis) {
        update(nowMillis);
        return Math.max(0, throwsRemaining);
    }

    public double getSecondsRemaining(long nowMillis) {
        update(nowMillis);
        return Math.max(0, expiresAtMillis - nowMillis) / 1000.0;
    }

    /** Center, left, and right yaws; wrapping keeps the fan continuous across +/-PI. */
    public static double[] fanYaws(double centerYaw) {
        double spread = PowerUpConfig.TRIPLE_SNOWBALL_SPREAD_RADIANS;
        return new double[] { AimResolver.wrapAngle(centerYaw),
                AimResolver.wrapAngle(centerYaw - spread), AimResolver.wrapAngle(centerYaw + spread) };
    }
}
