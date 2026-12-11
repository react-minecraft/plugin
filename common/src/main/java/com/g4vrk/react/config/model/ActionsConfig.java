package com.g4vrk.react.config.model;

import org.spongepowered.configurate.objectmapping.ConfigSerializable;

import java.util.List;
import java.util.Map;

/**
 * Typed view of {@code actions.yml} holding configured feedback and command action scripts.
 */
@ConfigSerializable
public record ActionsConfig(
        AlertAction alerts,
        Monitor monitor,
        Debug debug,
        BypassAction bypass,
        Reload reload,
        Reboot reboot,
        RcpAction rcps,
        TestAction test,
        UpdateAction updates,
        Update update,
        Help help,
        TextAction texts
) {

    /**
     * The actions of {@code /react alerts} and {@code /react monitor}. {@code onEnablePlayers} runs
     * when only some players are followed and gets their names in {@code <players>}.
     */
    public interface ReportToggle {

        List<String> onEnable();

        List<String> onEnablePlayers();

        List<String> onDisable();

    }

    @ConfigSerializable
    public record AlertAction(
            List<String> alert,
            List<String> onEnable,
            List<String> onEnablePlayers,
            List<String> onDisable
    ) implements ReportToggle {
    }

    @ConfigSerializable
    public record Monitor(
            List<String> message,
            List<String> onEnable,
            List<String> onEnablePlayers,
            List<String> onDisable
    ) implements ReportToggle {
    }

    @ConfigSerializable
    public record Debug(
            List<String> onEnable,
            List<String> onEnablePlayers,
            List<String> onDisable
    ) implements ReportToggle {
    }

    /**
     * The replies of {@code /react bypass}. {@code allChecks} and {@code forever} fill
     * {@code <check>} and {@code <duration>} when there is no check or end.
     */
    @ConfigSerializable
    public record BypassAction(
            List<String> granted,
            List<String> removed,
            List<String> cancelled,
            List<String> invalidCheck,
            List<String> invalidDuration,
            List<String> listHeader,
            List<String> listEntry,
            List<String> listFooter,
            List<String> listEmpty,
            String allChecks,
            String forever,
            List<String> usage
    ) {
    }

    @ConfigSerializable
    public record Reload(List<String> onStart, List<String> onFinish, List<String> onFailure) {
    }

    /**
     * {@code /react reboot}. The three texts go out while the plugin is unloaded, so they are plain
     * messages and not actions. The {@code extensions} lists answer {@code /react reboot <target>}.
     */
    @ConfigSerializable
    public record Reboot(
            List<String> starting,
            List<String> cancelled,
            String unloaded,
            String loaded,
            String failed,
            List<String> extensionsStarting,
            List<String> extensionsDone,
            List<String> extensionsUnknown
    ) {
    }

    @ConfigSerializable
    public record RcpAction(
            List<String> header,
            List<String> entry,
            List<String> entryWithStatus,
            List<String> react,
            String statusUnreachable
    ) {
    }

    /**
     * The replies of {@code /react test}. {@code flagged} and {@code clean} fill {@code <verdict>}.
     */
    @ConfigSerializable
    public record TestAction(
            List<String> usage,
            List<String> alertSent,
            List<String> inference,
            List<String> noPlayer,
            String flagged,
            String clean
    ) {
    }

    /**
     * Update notifications: a downloaded plugin jar, and a staged addon or RCP jar.
     */
    @ConfigSerializable
    public record UpdateAction(List<String> plugin, List<String> extension) {
    }

    /**
     * The replies of {@code /react update}, one run of them per component. {@code allCurrent}
     * answers a run that had nothing to report and {@code unknown} a name that matches nothing.
     */
    @ConfigSerializable
    public record Update(
            List<String> busy,
            List<String> unknown,
            List<String> allCurrent,
            List<String> current,
            List<String> downloadedPlugin,
            List<String> downloadedExtension,
            List<String> rebooted,
            List<String> rebootFailed,
            List<String> failed
    ) {
    }

    @ConfigSerializable
    public record TextAction(
            String unavailable,
            String noVersion,
            String version,
            String notChecked,
            String checkedNow,
            String checkedAgo,
            String playersOne,
            String playersFew,
            String playersMany,
            Map<String, String> updateLabels,
            String allChecks,
            String unitDay,
            String unitHour,
            String unitMinute,
            String unitSecond
    ) {
    }

    @ConfigSerializable
    public record Help(
            List<String> root,
            List<String> noPermission,
            List<String> unknownCommand,
            List<String> playerOnly
    ) {
    }

}
