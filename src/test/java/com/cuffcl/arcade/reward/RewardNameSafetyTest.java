package com.cuffcl.arcade.reward;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Player names substituted into reward console commands cannot smuggle extra arguments or commands. */
class RewardNameSafetyTest {

    @Test
    void onlyPlainNamesAreSubstituted() {
        assertTrue(RewardService.safePlayerName("Steve_123"));
        assertTrue(RewardService.safePlayerName(".BedrockUser"), "Floodgate prefix");
        assertFalse(RewardService.safePlayerName("bad name"));
        assertFalse(RewardService.safePlayerName("x; op Mallory"));
        assertFalse(RewardService.safePlayerName("a\nb"));
        assertFalse(RewardService.safePlayerName(""));
        assertFalse(RewardService.safePlayerName(null));
    }
}
