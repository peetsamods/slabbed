package com.slabbed.util;

/** Manual height steps stay within the range the visible targeting path can reach. */
public final class ManualDyEnvelope {

    /** One nudge, in blocks. The magnitude never travels on the wire — only a signed direction does. */
    public static final double STEP = 0.5d;

    /** Deepest authorable height. Pinned to the clip supplement's owner search depth. */
    public static final double MIN_DY = SlabbedOffsetRaycast.DEEPEST_TARGETABLE_DY;

    /** Shallowest authorable height: flush with the grid cell. */
    public static final double MAX_DY = 0.0d;

    private static final double EPS = 1.0e-9d;

    private ManualDyEnvelope() {
    }

    public static boolean inEnvelope(double dy) {
        return Double.isFinite(dy) && dy >= MIN_DY - EPS && dy <= MAX_DY + EPS;
    }

    /**
     * One step in {@code direction} from an IN-ENVELOPE current value, clamped to the envelope.
     * The caller MUST refuse an out-of-envelope current value first: clamping one would invert the
     * key's direction, because a stored {@code +1.0} stepped "up" would land on {@code 0.0} and move
     * the block DOWN by a full block.
     */
    public static double step(double current, int direction) {
        return Math.min(MAX_DY, Math.max(MIN_DY, current + direction * STEP));
    }
}
