/*
 * Copyright (c) 2026 CogTool contributors.
 * Licensed under the GNU Lesser General Public License, version 2.1 or later.
 */
package edu.cmu.cs.hcii.cogtool.model;

import java.util.Objects;

/**
 * Immutable values for an ACT-Touch gesture. Distances are in pixels and
 * angles in radians. This value does not track the current device state.
 */
public final class TouchGesture
{
    public enum Kind { TAP, TAP_HOLD, TAP_RELEASE, SWIPE, PINCH, ROTATE }
    public enum Hand { LEFT, RIGHT }
    // This order is used by ACT-Touch when selecting subsequent swipe fingers.
    public enum Finger { INDEX, MIDDLE, RING, PINKIE, THUMB }

    public final Kind kind;
    public final Hand hand;
    public final Finger finger;
    public final int fingerCount;
    /** Swipe speed 1-5; zero means use the model-wide ACT-Touch default. */
    public final int speed;
    public final double distance;
    public final double direction;
    public final double startWidth;
    public final double endWidth;
    public final double rotation;

    private TouchGesture(Kind kind, Hand hand, Finger finger, int fingerCount,
                         int speed, double distance, double direction,
                         double startWidth, double endWidth, double rotation)
    {
        this.kind = Objects.requireNonNull(kind, "kind");
        this.hand = Objects.requireNonNull(hand, "hand");
        this.finger = Objects.requireNonNull(finger, "finger");
        this.fingerCount = fingerCount;
        this.speed = speed;
        this.distance = canonicalZero(distance);
        this.direction = canonicalZero(direction);
        this.startWidth = canonicalZero(startWidth);
        this.endWidth = canonicalZero(endWidth);
        this.rotation = canonicalZero(rotation);
    }

    private static double finite(double value, String name)
    {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new IllegalArgumentException(name + " must be finite");
        }
        return value;
    }

    private static double nonnegative(double value, String name)
    {
        if (finite(value, name) < 0) {
            throw new IllegalArgumentException(name + " must be nonnegative");
        }
        return value;
    }

    private static double canonicalZero(double value)
    {
        return value == 0.0 ? 0.0 : value;
    }

    public static TouchGesture tap(Kind kind, Hand hand, Finger finger)
    {
        if (kind != Kind.TAP && kind != Kind.TAP_HOLD && kind != Kind.TAP_RELEASE) {
            throw new IllegalArgumentException("Expected a tap, hold, or release");
        }
        return new TouchGesture(kind, hand, finger, 1, 0, 0, 0, 0, 0, 0);
    }

    public static TouchGesture swipe(Hand hand, Finger finger, int fingerCount,
                                     double distance, double direction, int speed)
    {
        Objects.requireNonNull(finger, "finger");
        if (fingerCount < 1 || finger.ordinal() + fingerCount > Finger.values().length) {
            throw new IllegalArgumentException("Swipe finger count exceeds the available fingers");
        }
        if (speed < 0 || speed > 5) {
            throw new IllegalArgumentException("Swipe speed must be 0 (default) or between 1 and 5");
        }
        return new TouchGesture(Kind.SWIPE, hand, finger, fingerCount, speed,
                                nonnegative(distance, "distance"),
                                finite(direction, "direction"), 0, 0, 0);
    }

    public static TouchGesture pinch(Hand hand, Finger finger,
                                     double startWidth, double endWidth)
    {
        requireNonThumb(finger);
        return new TouchGesture(Kind.PINCH, hand, finger, 2, 0, 0, 0,
                                nonnegative(startWidth, "start width"),
                                nonnegative(endWidth, "end width"), 0);
    }

    public static TouchGesture rotate(Hand hand, Finger finger, double radians)
    {
        requireNonThumb(finger);
        return new TouchGesture(Kind.ROTATE, hand, finger, 2, 0, 0, 0, 0, 0,
                                finite(radians, "rotation"));
    }

    private static void requireNonThumb(Finger finger)
    {
        Objects.requireNonNull(finger, "finger");
        if (finger == Finger.THUMB) {
            throw new IllegalArgumentException("Pinch and rotate require a finger and thumb");
        }
    }

    /** Stable, locale-independent representation for project persistence. */
    public String encode()
    {
        return kind.name() + "," + hand.name() + "," + finger.name() + "," +
               fingerCount + "," + speed + "," + Double.toString(distance) + "," +
               Double.toString(direction) + "," + Double.toString(startWidth) + "," +
               Double.toString(endWidth) + "," + Double.toString(rotation);
    }

    /** Decode through the public factories so malformed values are rejected. */
    public static TouchGesture decode(String value)
    {
        Objects.requireNonNull(value, "gesture");
        String[] fields = value.split(",", -1);
        if (fields.length != 10) throw new IllegalArgumentException("Invalid touch gesture");
        Kind kind = Kind.valueOf(fields[0]);
        Hand hand = Hand.valueOf(fields[1]);
        Finger finger = Finger.valueOf(fields[2]);
        int count = Integer.parseInt(fields[3]);
        int speed = Integer.parseInt(fields[4]);
        double distance = Double.parseDouble(fields[5]);
        double direction = Double.parseDouble(fields[6]);
        double start = Double.parseDouble(fields[7]);
        double end = Double.parseDouble(fields[8]);
        double rotation = Double.parseDouble(fields[9]);
        TouchGesture result;
        switch (kind) {
            case TAP: case TAP_HOLD: case TAP_RELEASE:
                result = tap(kind, hand, finger); break;
            case SWIPE:
                result = swipe(hand, finger, count, distance, direction, speed); break;
            case PINCH:
                result = pinch(hand, finger, start, end); break;
            case ROTATE:
                result = rotate(hand, finger, rotation); break;
            default: throw new IllegalArgumentException("Invalid gesture kind");
        }
        // Reject ignored or non-canonical fields rather than silently losing data.
        if (result.fingerCount != count || result.speed != speed ||
            Double.compare(result.distance, canonicalZero(distance)) != 0 ||
            Double.compare(result.direction, canonicalZero(direction)) != 0 ||
            Double.compare(result.startWidth, canonicalZero(start)) != 0 ||
            Double.compare(result.endWidth, canonicalZero(end)) != 0 ||
            Double.compare(result.rotation, canonicalZero(rotation)) != 0) {
            throw new IllegalArgumentException("Invalid parameters for " + kind);
        }
        return result;
    }

    @Override
    public boolean equals(Object object)
    {
        if (!(object instanceof TouchGesture)) return false;
        TouchGesture other = (TouchGesture) object;
        return kind == other.kind && hand == other.hand && finger == other.finger &&
               fingerCount == other.fingerCount && speed == other.speed &&
               Double.compare(distance, other.distance) == 0 &&
               Double.compare(direction, other.direction) == 0 &&
               Double.compare(startWidth, other.startWidth) == 0 &&
               Double.compare(endWidth, other.endWidth) == 0 &&
               Double.compare(rotation, other.rotation) == 0;
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(kind, hand, finger, fingerCount, speed, distance,
                            direction, startWidth, endWidth, rotation);
    }
}
