package com.greatestsnowman.server;

/** Utility-style finite state selection; every target is supplied by BotController perception. */
public final class UtilityBotBrain extends BotBrain {
    @Override public Decision decide(Situation s) {
        BotDifficulty.Level d = s.difficulty();
        PlayerState bot = s.bot();
        double hp = bot.getHealth();
        if (s.incomingSnowball() && s.randomRoll() < d.dodgeChance()) {
            double dx = bot.getX() - s.targetX(), dz = bot.getZ() - s.targetZ();
            return new Decision(BotState.DODGE, bot.getX() - dz * 2.5, bot.getZ() + dx * 2.5,
                    !d.dashDodge(), d.dashDodge(), false);
        }
        if (d.retreatHeal() && hp < 30) {
            if (s.visibleGift() != null && "HEAL".equals(s.visibleGift().getType()))
                return new Decision(BotState.SEEK_GIFT, s.visibleGift().getX(), s.visibleGift().getZ(), false, true, false);
            double dx = bot.getX() - s.targetX(), dz = bot.getZ() - s.targetZ();
            return new Decision(BotState.RETREAT, bot.getX() + dx * 2.5, bot.getZ() + dz * 2.5, false, true, false);
        }
        if (d.gifts() && s.visibleGift() != null)
            return new Decision(BotState.SEEK_GIFT, s.visibleGift().getX(), s.visibleGift().getZ(), false, false, false);
        if (s.visibleTarget() != null) {
            if (d.cover() && hp < 55 && s.randomRoll() < 0.45)
                return new Decision(BotState.TAKE_COVER, s.coverX(), s.coverZ(), false, true, true);
            if (d.flanking() && s.randomRoll() < 0.4) {
                double dx = s.targetX() - bot.getX(), dz = s.targetZ() - bot.getZ();
                return new Decision(BotState.FLANK, s.targetX() + dz * 0.22, s.targetZ() - dx * 0.22,
                        false, false, true);
            }
            double distance = Math.hypot(s.targetX() - bot.getX(), s.targetZ() - bot.getZ());
            return new Decision(BotState.ENGAGE,
                    distance > 8 ? s.targetX() : s.roamX(),
                    distance > 8 ? s.targetZ() : s.roamZ(), false,
                    d.cover() && s.randomRoll() < 0.25, true);
        }
        if (d.centerControl()) return new Decision(BotState.ROAM, 0, 0, false, false, false);
        return new Decision(BotState.ROAM, s.roamX(), s.roamZ(), false, false, false);
    }
}
