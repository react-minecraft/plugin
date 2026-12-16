package com.g4vrk.react.config.model;

import org.spongepowered.configurate.objectmapping.ConfigSerializable;

import java.util.List;

/**
 * Reporting policy for a local movement check. The provider owns its observation settings.
 */
@ConfigSerializable
public record MovementConfig(List<String> debug) implements CheckConfig {
}
