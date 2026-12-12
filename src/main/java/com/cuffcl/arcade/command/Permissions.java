package com.cuffcl.arcade.command;

/** Permission nodes. */
public final class Permissions {

    public static final String JOIN = "arcade.join";
    public static final String STATS = "arcade.stats";
    public static final String ADMIN = "arcade.admin";
    public static final String SETUP = "arcade.setup";
    public static final String START = "arcade.start";
    public static final String RELOAD = "arcade.reload";
    public static final String BYPASS = "arcade.bypass";
    /** Visual QA previews; staging and development only. */
    public static final String QA = "arcade.qa";
    public static final String REWARDS = "arcade.rewards";
    public static final String REWARDS_COMMANDS = "arcade.rewards.commands";
    public static final String CLAIM = "arcade.claim";

    private Permissions() {
    }
}
