package com.greatestsnowman.server;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Converts limited perception and tactical decisions to the same validated PlayerState input. */
public final class BotController {
    private static final long THINK_INTERVAL_MS = 100;
    private static final double SIGHT_RANGE = 32;
    private static final double HEARING_RANGE = 8;
    private final PlayerState player;
    private final BotDifficulty.Level difficulty;
    private final BotBrain brain = new UtilityBotBrain();
    private final Random random;
    private final Map<String, Seen> seenTargets = new HashMap<>();
    private List<NavigationGrid.Point> path = List.of();
    private int pathIndex;
    private long nextThinkAt;
    private long lastPathAt;
    private long lastProgressAt;
    private long targetAcquiredAt;
    private long chargeStartedAt;
    private long targetStillSince;
    private double lastTargetX, lastTargetZ;
    private double lastHeardX, lastHeardZ;
    private long lastHeardAt;
    private double lastX, lastZ, goalX = Double.NaN, goalZ = Double.NaN;
    private String currentTargetId;
    private boolean stationaryTarget;
    private boolean charging;
    private BotState state = BotState.ROAM;

    public BotController(PlayerState player, BotDifficulty.Level difficulty) {
        this.player = player;
        this.difficulty = difficulty;
        random = new Random(player.getId().hashCode() * 31L + difficulty.level());
        lastX = player.getX(); lastZ = player.getZ();
        lastProgressAt = System.currentTimeMillis();
    }

    /** Called by the ordinary 30 Hz room tick; tactical work runs only at 10 Hz. */
    public void update(GameRoom room, NavigationGrid navigation, long now) {
        if (now < nextThinkAt || !player.isAlive()) return;
        nextThinkAt = now + THINK_INTERVAL_MS;
        double x = player.getX(), z = player.getZ();
        if (Math.hypot(x - lastX, z - lastZ) > 0.22) {
            lastX = x; lastZ = z; lastProgressAt = now;
        }
        boolean stuck = now - lastProgressAt > 1400 && !Double.isNaN(goalX)
                && Math.hypot(goalX - x, goalZ - z) > 2.0;

        PlayerState target = chooseTarget(room.getPlayers(), navigation, x, z, now);
        PowerUp gift = chooseVisibleGift(room.getPowerUps(), navigation, x, z);
        boolean incoming = hasIncomingSnowball(room.getSnowballs(), x, z);
        double targetX = target != null ? target.getX() : rememberedX(now, x);
        double targetZ = target != null ? target.getZ() : rememberedZ(now, z);
        boolean needsRoam = Double.isNaN(goalX) || pathIndex >= path.size()
                && Math.hypot(goalX - x, goalZ - z) < 2.0;
        NavigationGrid.Point roam = needsRoam
                ? now - lastHeardAt < 1500 && target == null
                    ? new NavigationGrid.Point(lastHeardX, lastHeardZ) : navigation.randomOpenPoint()
                : new NavigationGrid.Point(goalX, goalZ);
        NavigationGrid.Point cover = difficulty.cover() && target != null && player.getHealth() < 55
                ? coverPoint(room.getArena(), navigation, x, z, targetX, targetZ) : roam;
        BotBrain.Decision decision = brain.decide(new BotBrain.Situation(player, target, gift, incoming, stuck,
                roam.x(), roam.z(), cover.x(), cover.z(), targetX, targetZ, difficulty, random.nextDouble()));
        state = decision.state();
        player.setBotState(state.name());

        double chosenX = decision.goalX(), chosenZ = decision.goalZ();
        if (decision.state() == BotState.ENGAGE && target != null) {
            double distance = Math.hypot(target.getX() - x, target.getZ() - z);
            if (distance <= 8) { chosenX = x; chosenZ = z; }
        }
        boolean holdPosition = decision.state() == BotState.ENGAGE && target != null
                && Math.hypot(target.getX() - x, target.getZ() - z) <= 8;
        if (holdPosition) { path = List.of(); pathIndex = 0; goalX = x; goalZ = z; }
        else followPath(navigation, x, z, chosenX, chosenZ, now, stuck);
        NavigationGrid.Point next = pathIndex < path.size() ? path.get(pathIndex) : null;
        double moveYaw = next == null ? player.getYaw() : Math.atan2(next.x() - x, next.z() - z);
        double moveX = 0, moveZ = next == null ? 0 : 1;
        if (decision.state() == BotState.DODGE && target != null) moveX = 0.65;

        double aimYaw = player.getYaw(), aimPitch = 0;
        if (target != null) {
            Seen prior = seenTargets.get(target.getId());
            double leadX = 0, leadZ = 0;
            if (prior != null && now > prior.at()) {
                double elapsed = Math.max(0.05, (now - prior.at()) / 1000.0);
                leadX = (target.getX() - prior.x()) / elapsed * difficulty.targetLeading() * 0.22;
                leadZ = (target.getZ() - prior.z()) / elapsed * difficulty.targetLeading() * 0.22;
            }
            if (currentTargetId == null || !target.getId().equals(currentTargetId)) {
                targetStillSince = now;
                lastTargetX = target.getX(); lastTargetZ = target.getZ();
            } else if (Math.hypot(target.getX() - lastTargetX, target.getZ() - lastTargetZ) >= 0.12) {
                targetStillSince = now;
                lastTargetX = target.getX(); lastTargetZ = target.getZ();
            }
            stationaryTarget = now - targetStillSince >= 500;
            seenTargets.put(target.getId(), new Seen(target.getX(), target.getZ(), now));
            double dx = target.getX() + leadX - x, dz = target.getZ() + leadZ - z;
            double distance = Math.max(0.5, Math.hypot(dx, dz));
            double error = Math.toRadians(difficulty.aimErrorDegrees()) * random.nextGaussian() * 0.42;
            aimYaw = Math.atan2(dx, dz) + error;
            aimPitch = Math.max(-0.35, Math.min(0.35, Math.atan2(0.3, distance)));
            if (!target.getId().equals(currentTargetId)) {
                currentTargetId = target.getId();
                targetAcquiredAt = now;
                stationaryTarget = false;
            }
        } else {
            currentTargetId = null;
            charging = false;
            if (player.isCharging()) room.throwSnowball(player.getId());
        }

        double bodyYaw = target != null ? aimYaw : moveYaw;
        player.setInput(moveX, moveZ, moveYaw, bodyYaw, aimYaw, aimPitch,
                target != null, decision.crouch(), decision.dash());
        if (target != null && decision.attack() && now - targetAcquiredAt >= difficulty.reactionMs()
                && Math.hypot(target.getX() - x, target.getZ() - z) < SIGHT_RANGE) {
            boolean shouldCharge = difficulty.chargedThrows() && stationaryTarget
                    && target.getHealth() <= 52;
            if (!charging && !player.isCharging()) {
                room.startCharge(player.getId());
                charging = player.isCharging();
                chargeStartedAt = now;
            } else if (charging && now - chargeStartedAt >= (shouldCharge ? 1220 : 240)) {
                room.throwSnowball(player.getId());
                charging = false;
            }
        }
    }

    public BotState getState() { return state; }

    private PlayerState chooseTarget(List<PlayerState> players, NavigationGrid navigation,
                                     double x, double z, long now) {
        PlayerState bestVisible = null, heard = null;
        double bestDistance = Double.POSITIVE_INFINITY, weakest = Double.POSITIVE_INFINITY;
        for (PlayerState candidate : players) {
            if (candidate == player) continue;
            if (!candidate.isAlive()) continue;
            double distance = Math.hypot(candidate.getX() - x, candidate.getZ() - z);
            if (distance <= HEARING_RANGE && (heard == null || distance < Math.hypot(heard.getX() - x, heard.getZ() - z))) heard = candidate;
            if (distance > SIGHT_RANGE || !navigation.hasLineOfSight(x, z, candidate.getX(), candidate.getZ())) continue;
            if (difficulty.focusWeakest()) {
                if (candidate.getHealth() < weakest) { weakest = candidate.getHealth(); bestVisible = candidate; }
            } else if (distance < bestDistance) { bestDistance = distance; bestVisible = candidate; }
        }
        if (bestVisible != null) {
            return bestVisible;
        }
        // Hearing reveals only an approximate position and never permits a throw through a wall.
        if (heard != null) {
            Seen old = seenTargets.get(heard.getId());
            if (old == null || now - old.at() > 1500) {
                lastHeardX = Math.rint(heard.getX() / 3) * 3;
                lastHeardZ = Math.rint(heard.getZ() / 3) * 3;
                lastHeardAt = now;
                seenTargets.put(heard.getId(), new Seen(lastHeardX, lastHeardZ, now));
            }
        }
        return null;
    }

    private PowerUp chooseVisibleGift(List<PowerUp> powerUps, NavigationGrid navigation, double x, double z) {
        PowerUp result = null; double best = 18;
        for (PowerUp pickup : powerUps) {
            double distance = Math.hypot(pickup.getX() - x, pickup.getZ() - z);
            if (distance < best && navigation.hasLineOfSight(x, z, pickup.getX(), pickup.getZ())) {
                best = distance; result = pickup;
            }
        }
        return result;
    }

    private boolean hasIncomingSnowball(List<SnowballState> balls, double x, double z) {
        for (SnowballState ball : balls) {
            if (!ball.isLaunched() || ball.getOwnerId().equals(player.getId())) continue;
            double vx = ball.getX() - ball.getPreviousX(), vz = ball.getZ() - ball.getPreviousZ();
            double length = vx * vx + vz * vz;
            if (length < 1e-7) continue;
            double t = Math.max(0, Math.min(1, ((x - ball.getPreviousX()) * vx + (z - ball.getPreviousZ()) * vz) / length));
            double nearX = ball.getPreviousX() + vx * t, nearZ = ball.getPreviousZ() + vz * t;
            if (Math.hypot(nearX - x, nearZ - z) < 3.2) return true;
        }
        return false;
    }

    private NavigationGrid.Point coverPoint(ArenaMap arena, NavigationGrid navigation, double x, double z,
                                            double targetX, double targetZ) {
        NavigationGrid.Point best = navigation.randomOpenPoint();
        double score = Double.POSITIVE_INFINITY;
        double awayX = x - targetX, awayZ = z - targetZ, len = Math.max(0.01, Math.hypot(awayX, awayZ));
        for (var wall : arena.getWalls()) {
            double wx = ((Number) wall.get("x")).doubleValue(), wz = ((Number) wall.get("z")).doubleValue();
            double offset = Math.max(((Number) wall.get("width")).doubleValue(), ((Number) wall.get("depth")).doubleValue()) * 0.5 + 1.1;
            double cx = wx + awayX / len * offset, cz = wz + awayZ / len * offset;
            if (!navigation.hasLineOfSight(cx, cz, targetX, targetZ)) {
                double candidate = Math.hypot(cx - x, cz - z);
                if (candidate < score) { score = candidate; best = new NavigationGrid.Point(cx, cz); }
            }
        }
        return best;
    }

    private void followPath(NavigationGrid navigation, double x, double z, double gx, double gz,
                            long now, boolean stuck) {
        boolean changed = Double.isNaN(goalX) || Math.hypot(gx - goalX, gz - goalZ) > 2.0;
        boolean failedPathRetry = path.isEmpty() && now - lastPathAt > 1000;
        if (changed || stuck || failedPathRetry) {
            path = navigation.findPath(x, z, gx, gz);
            goalX = gx; goalZ = gz; pathIndex = 0; lastPathAt = now;
            lastProgressAt = now;
        }
        while (pathIndex < path.size() && Math.hypot(path.get(pathIndex).x() - x, path.get(pathIndex).z() - z) < 1.1) pathIndex++;
    }

    private double rememberedX(long now, double fallback) {
        return now - lastHeardAt < 1500 ? lastHeardX : fallback;
    }
    private double rememberedZ(long now, double fallback) {
        return now - lastHeardAt < 1500 ? lastHeardZ : fallback;
    }
    private record Seen(double x, double z, long at) { }
}
