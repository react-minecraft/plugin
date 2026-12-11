package com.g4vrk.react.update;

/**
 * How {@code /react update} left one component.
 */
public enum UpdateOutcome {

    /**
     * The running jar is the latest release.
     */
    UP_TO_DATE,

    /**
     * A newer jar is staged and waits for a reboot or a server restart.
     */
    DOWNLOADED,

    /**
     * An addon or RCP was downloaded and rebooted.
     */
    REBOOTED,

    /**
     * An addon or RCP was downloaded and its reboot did not succeed.
     */
    REBOOT_FAILED,

    /**
     * The check or the download failed.
     */
    FAILED

}
