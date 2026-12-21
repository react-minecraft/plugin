package com.g4vrk.react.bukkit;

import com.g4vrk.react.bukkit.sender.BukkitPlatformSender;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks that the Bukkit artifact declares a standard Bukkit plugin entry point.
 */
final class SpigotDistributionTest {

    @Test
    void descriptorTargetsBukkitPlugin() throws IOException {

        assertTrue(JavaPlugin.class.isAssignableFrom(SpigotPlugin.class));
        try (InputStream descriptor = getClass().getResourceAsStream("/plugin.yml")) {
            assertTrue(descriptor != null, "plugin.yml must be packaged in the Bukkit distribution");
            final String content = new String(descriptor.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(content.contains("main: com.g4vrk.react.bukkit.SpigotPlugin"));
        }

    }

    @Test
    void bypassAndVerbosePermissionsAreNeverGrantedByDefault() throws IOException {

        final Map<?, ?> permissions;
        try (InputStream descriptor = getClass().getResourceAsStream("/plugin.yml")) {
            assertTrue(descriptor != null, "plugin.yml must be packaged in the Bukkit distribution");
            final Map<?, ?> description = new Yaml().load(descriptor);
            permissions = (Map<?, ?>) description.get("permissions");
        }

        assertTrue(permissions.containsKey("react.bypass.aim-ai"), "react.bypass.aim-ai must be declared so operators do not inherit it");
        for (final Map.Entry<?, ?> entry : permissions.entrySet()) {
            final String name = entry.getKey().toString();
            final Map<?, ?> node = (Map<?, ?>) entry.getValue();
            final PermissionDefault value = PermissionDefault.getByName(String.valueOf(node.get("default")));
            assertTrue(value == PermissionDefault.OP || value == PermissionDefault.FALSE, name + " must be limited to operators or nobody");
            if (name.startsWith("react.bypass") || name.startsWith("react.verbose")) {
                assertEquals(PermissionDefault.FALSE, value, name + " must not be granted to operators");
            }
            final Object children = node.get("children");
            if (children instanceof Map<?, ?>) {
                for (final Object child : ((Map<?, ?>) children).keySet()) {
                    assertFalse(child.toString().startsWith("react.bypass"), name + " must not grant check bypass " + child);
                }
            }
        }

    }

    @Test
    void spigotSenderReceivesAdventureTextThroughLegacyApi() {

        final AtomicReference<String> sentMessage = new AtomicReference<>();
        final CommandSender sender = (CommandSender) Proxy.newProxyInstance(
                CommandSender.class.getClassLoader(),
                new Class<?>[]{CommandSender.class},
                (proxy, method, arguments) -> {
                    if (method.getName().equals("sendMessage") && arguments != null && arguments.length == 1) {
                        sentMessage.set((String) arguments[0]);
                    }
                    return null;
                }
        );

        new BukkitPlatformSender(sender).sendMessage(Component.text("hello", NamedTextColor.RED));

        assertEquals("§chello", sentMessage.get());

    }

}
