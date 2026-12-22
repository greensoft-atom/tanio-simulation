package io.tanio.gameserver.bot;

import io.tanio.gameserver.world.Tank;

/**
 * The mind of one bot: what it does now, its target and its timers (movement-and-physics.md §9). Plain data; only
 * {@link BotBrain} changes it, on the worker thread of the room. Angles are radians, clockwise from up (+z); times are ticks.
 */
final class Bot {

    enum State {
        /** No target: wanders. */
        NORMAL,
        /** A shape is near: shoots it. */
        FARM,
        /** A tank is near: fights it. */
        HUNT,
        /** A tank is near and the own health is low: runs away and shoots back. */
        RUN
    }

    final Tank tank;
    final BotPlan plan;
    /** The tick of the join, for the order of leaving. */
    final long joinedAtTick;

    /** +1 or −1: the side of its circles and turns, chosen at the join. */
    int side = 1;
    State state = State.NORMAL;
    /** The tank id of a HUNT or RUN target, else 0. */
    int targetTank;
    /** The shape slot of a FARM target, else −1. */
    int targetShape = -1;
    /** The serial of the target's life or appearance: a new life or a new shape in the slot is another target. */
    int targetSerial;
    long nextSearchTick;

    /** The direction of the movement; NORMAL turns it a little every tick. */
    double heading;
    /** The direction of the turret; it turns at most 300° per second. */
    double aim;
    /** NORMAL: the turn per tick, chosen every second. */
    double wanderTurn;
    long nextWanderTick;
    /** HUNT and RUN: the angle away from the direct line to the enemy, chosen from time to time. */
    double offset;
    long nextOffsetTick;
    /** HUNT: the distance band of the offset; a new band chooses a new offset at once. */
    int band = -1;
    /** Drones attack for 2 s, then come back for 1 s. */
    boolean dronesOut;
    long nextDroneSwitchTick;

    Bot(Tank tank, BotPlan plan, long joinedAtTick) {
        this.tank = tank;
        this.plan = plan;
        this.joinedAtTick = joinedAtTick;
    }

    void forgetTarget() {
        state = State.NORMAL;
        targetTank = 0;
        targetShape = -1;
        targetSerial = 0;
    }

    @Override
    public String toString() {
        return "bot " + tank + " " + state + " plan " + plan;
    }
}
