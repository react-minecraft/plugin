package com.g4vrk.react.api.channel;

import com.g4vrk.react.api.channel.impl.ReportChannel;
import net.kyori.adventure.audience.Audience;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies that a channel skips recipients that already received the report through another one.
 */
final class ReportChannelExclusionTest {

    @Test
    void skipsRecipientsOfExcludedChannel() {

        final ReportChannel alerts = new ReportChannel();
        final ReportChannel monitor = new ReportChannel();
        final Audience both = new Audience() { };
        final Audience monitorOnly = new Audience() { };
        final List<Audience> delivered = new ArrayList<>();

        alerts.subscribe(both);
        monitor.subscribe(both);
        monitor.subscribe(monitorOnly);
        monitor.delivery((recipient, report) -> delivered.add(recipient));

        final CheckReport report = new CheckReport(UUID.randomUUID(), "Steve", "Aim-AI", "aim-ai", 1.0, "");

        monitor.publish(report, alerts);
        assertEquals(List.of(monitorOnly), delivered);

        delivered.clear();
        monitor.publish(report);
        assertEquals(2, delivered.size());

    }

}
