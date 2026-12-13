package net.tracen.umapyoi.race;

/**
 * A race that starts on one loop's own stretch and goes on round another (Nakayama's Arima Kinen: the outer course to
 * where it meets the inner one, then a lap of the inner): laid out as the first loop's at the start, and switched to its
 * own loop's layout ({@link RaceWorld#loopSwitch}) once every runner is past the join, or at the latest when the leader
 * is about to come round to where the two layouts differ. Players not past the join then are out of the race
 * ({@link RaceSession}): they were idling at the gate.
 *
 * @param mergeAt    race progress (blocks from the start) just past the join
 * @param deadlineAt race progress at which the leader must find the race's own layout
 */
record LoopSwitch(double mergeAt, double deadlineAt, Runnable start) {
}
