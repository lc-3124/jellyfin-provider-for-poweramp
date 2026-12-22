// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf;

/**
 * Minimal shell service running in a Shizuku UserService process (adb/root identity).
 * Only runs argv-style commands (no shell), used to swap the system document picker.
 */
interface IShellService {
    String exec(in String[] argv) = 1;

    // Reserved destroy transaction code used by the Shizuku server.
    void destroy() = 16777114;
}
