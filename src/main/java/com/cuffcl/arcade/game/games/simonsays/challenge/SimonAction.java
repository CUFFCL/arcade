package com.cuffcl.arcade.game.games.simonsays.challenge;


/**
 * Every atomic thing Simon can ask for. Each action declares how it is detected, which body
 * "channel" it uses (two actions on the same channel can contradict each other), what arena
 * capability it needs. Only server-detectable actions exist here (Simon's lines: SimonVoiceLibrary).
 */
public enum SimonAction {
    JUMP(Kind.EVENT, Channel.BODY, "JUMP", null, true),
    SNEAK(Kind.EVENT, Channel.POSTURE, "SNEAK", null, true),
    PUNCH(Kind.EVENT, Channel.HAND, "PUNCH", null, true),
    PUNCH_AIR(Kind.EVENT, Channel.HAND, "PUNCH THE AIR", null, true),
    RIGHT_CLICK(Kind.EVENT, Channel.HAND, "RIGHT CLICK", null, true),
    SPRINT(Kind.EVENT, Channel.SPRINT, "SPRINT", null, true),
    SWITCH_SLOT(Kind.EVENT, Channel.SLOT, "SWITCH HOTBAR SLOT", null, true),
    SELECT_SLOT(Kind.STATE, Channel.SLOT, "SELECT SLOT %s", null, true),
    LOOK_UP(Kind.STATE, Channel.PITCH, "LOOK UP", null, true),
    LOOK_DOWN(Kind.STATE, Channel.PITCH, "LOOK DOWN", null, true),
    LOOK_LEFT(Kind.STATE, Channel.YAW, "LOOK LEFT", null, true),
    LOOK_RIGHT(Kind.STATE, Channel.YAW, "LOOK RIGHT", null, true),
    TURN_AROUND(Kind.STATE, Channel.YAW, "TURN AROUND", null, true),
    FACE_CENTER(Kind.STATE, Channel.YAW, "FACE THE CENTER", null, true),
    FACE_AWAY(Kind.STATE, Channel.YAW, "FACE AWAY FROM THE CENTER", null, true),
    LOOK_AT_SIMON(Kind.STATE, Channel.VIEW, "LOOK AT SIMON", Capability.SIMON_TARGET, true),
    LOOK_AWAY_SIMON(Kind.STATE, Channel.VIEW, "LOOK AWAY FROM SIMON", Capability.SIMON_TARGET, true),
    STOP_SNEAKING(Kind.STATE, Channel.POSTURE, "STOP SNEAKING", null, true),
    STOP_SPRINTING(Kind.STATE, Channel.SPRINT, "STOP SPRINTING", null, true),
    STAND_STILL(Kind.STILL, Channel.POSITION, "STAND STILL", null, false),
    FREEZE(Kind.STILL, Channel.POSITION, "FREEZE", null, false),
    STOP_MOVING(Kind.STILL, Channel.POSITION, "STOP MOVING", null, false),
    MOVE(Kind.DISPLACEMENT, Channel.POSITION, "MOVE", null, true),
    MOVE_FORWARD(Kind.DISPLACEMENT, Channel.POSITION, "MOVE FORWARD", null, true),
    MOVE_BACKWARD(Kind.DISPLACEMENT, Channel.POSITION, "MOVE BACKWARD", null, true),
    MOVE_LEFT(Kind.DISPLACEMENT, Channel.POSITION, "MOVE LEFT", null, true),
    MOVE_RIGHT(Kind.DISPLACEMENT, Channel.POSITION, "MOVE RIGHT", null, true),
    STAND_ON(Kind.STATE, Channel.POSITION, "STAND ON %s", Capability.COLOR_ZONES, true),
    STAY_OFF(Kind.STATE, Channel.POSITION, "STAY OFF %s", Capability.COLOR_ZONES, true),
    GO_CENTER(Kind.STATE, Channel.POSITION, "MOVE TO THE CENTER", null, true),
    GO_EDGE(Kind.STATE, Channel.POSITION, "MOVE TO THE EDGE", null, true),
    ENTER_CIRCLE(Kind.STATE, Channel.POSITION, "ENTER THE CIRCLE", Capability.CIRCLE, true),
    LEAVE_CIRCLE(Kind.STATE, Channel.POSITION, "LEAVE THE CIRCLE", Capability.CIRCLE, true),
    INSIDE_RING(Kind.STATE, Channel.POSITION, "STAND INSIDE THE RING", Capability.CIRCLE, true),
    OUTSIDE_RING(Kind.STATE, Channel.POSITION, "STAND OUTSIDE THE RING", Capability.CIRCLE, true),
    ENTER_MARKER(Kind.STATE, Channel.POSITION, "ENTER THE MARKED ZONE", Capability.MARKERS, true),
    LEAVE_MARKER(Kind.STATE, Channel.POSITION, "LEAVE THE MARKED ZONE", Capability.MARKERS, true),
    RECALL_COLOR(Kind.STATE, Channel.POSITION, "GO TO THE COLOR I TOLD YOU TO REMEMBER", Capability.COLOR_ZONES, true),
    RECALL_SLOT(Kind.STATE, Channel.SLOT, "SELECT THE SLOT I TOLD YOU TO REMEMBER", null, true);

    /** How the action is detected. */
    public enum Kind {
        /** Counted input events (jump, punch...). */
        EVENT,
        /** A state checked at the deadline (look up, stand on red...). */
        STATE,
        /** Measured movement from the start position. */
        DISPLACEMENT,
        /** No movement during the window after a short reaction grace. */
        STILL
    }

    /** Body channel; two actions on the same channel in one compound may contradict. */
    public enum Channel { BODY, POSTURE, HAND, SPRINT, SLOT, PITCH, YAW, VIEW, POSITION }

    private final Kind kind;
    private final Channel channel;
    private final String text;
    private final Capability capability;
    private final boolean fakeable;

    SimonAction(Kind kind, Channel channel, String text, Capability capability, boolean fakeable) {
        this.kind = kind;
        this.channel = channel;
        this.text = text;
        this.capability = capability;
        this.fakeable = fakeable;
    }

    public Kind kind() {
        return kind;
    }

    public Channel channel() {
        return channel;
    }

    /** Display text; {@code %s} is replaced by the colour or slot parameter. */
    public String text() {
        return text;
    }

    public Capability capability() {
        return capability;
    }

    /**
     * Whether ignoring this command as a decoy is observable. Stillness commands are not: doing
     * nothing and obeying look the same, so a decoy of them can never be failed.
     */
    public boolean fakeable() {
        return fakeable;
    }

    public boolean needsColor() {
        return this == STAND_ON || this == STAY_OFF;
    }

    public boolean needsSlot() {
        return this == SELECT_SLOT;
    }

    /** Whether the action changes where the player stands (needs travel time). */
    public boolean needsTravel() {
        return channel == Channel.POSITION && kind == Kind.STATE;
    }

    /** Whether the requested orientation depends on where the player stands (centre, Simon). */
    public boolean aimsAtPoint() {
        return this == FACE_CENTER || this == FACE_AWAY || this == LOOK_AT_SIMON || this == LOOK_AWAY_SIMON;
    }

    /** Whether the action moves the player's feet (incompatible with stillness). */
    public boolean movesFeet() {
        return channel == Channel.POSITION && kind != Kind.STILL || this == JUMP || this == SPRINT;
    }
}
