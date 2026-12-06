package com.g4vrk.react.check.impl.aim;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class AimAIEnforcementTest {

    @Test
    void allModelsFlagAtTheFixedThreshold() {
        assertFalse(AimAI.isFlagged(Math.nextDown(0.9D)));
        assertTrue(AimAI.isFlagged(0.9D));
        assertTrue(AimAI.isFlagged(Math.nextUp(0.9D)));
    }

}
