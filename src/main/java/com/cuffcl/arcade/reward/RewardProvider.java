package com.cuffcl.arcade.reward;

/**
 * Base of every reward provider. Providers are called on the main thread and must return quickly;
 * a {@code false} result marks the delivery as failed so it can be retried later.
 */
public interface RewardProvider {

    /** Short identifier shown in logs and the debug command. */
    String id();

    /** Whether the provider can currently deliver rewards. */
    default boolean isAvailable() {
        return true;
    }
}
