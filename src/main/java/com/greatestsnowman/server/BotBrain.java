package com.greatestsnowman.server;

/** POLYMORPHISM: each brain selects its next tactical state from fair local perceptions. */
public abstract class BotBrain {
    public abstract Decision decide(Situation situation);

    public record Situation(PlayerState bot, PlayerState visibleTarget, PowerUp visibleGift,
                            boolean incomingSnowball, boolean stuck, double roamX, double roamZ,
                            double coverX, double coverZ, double targetX, double targetZ,
                            BotDifficulty.Level difficulty, double randomRoll) { }
    public record Decision(BotState state, double goalX, double goalZ, boolean dash,
                           boolean crouch, boolean attack) { }
}
