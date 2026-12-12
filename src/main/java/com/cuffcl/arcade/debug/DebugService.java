package com.cuffcl.arcade.debug;

import java.util.function.BooleanSupplier;
import java.util.logging.Logger;

/** Debug logging gate plus global timing instrumentation. */
public final class DebugService {

    private final Logger logger;
    private final BooleanSupplier enabled;
    private final TickTimer managerTimer = new TickTimer(200);

    public DebugService(Logger logger, BooleanSupplier enabled) {
        this.logger = logger;
        this.enabled = enabled;
    }

    public boolean enabled() {
        return enabled.getAsBoolean();
    }

    /** Logs only when debug mode is on. Never call per tick with string building outside a guard. */
    public void log(String message) {
        if (enabled.getAsBoolean()) {
            logger.info("[debug] " + message);
        }
    }

    public TickTimer managerTimer() {
        return managerTimer;
    }
}
