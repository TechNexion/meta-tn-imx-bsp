SWUpdate A/B health confirmation
===============================

The swu-double override installs tn-swu-health. The single-slot startup hook
is unchanged. U-Boot must already implement bootslot=a/b, a positive
bootlimit, persistent bootcount, and rollback of unconfirmed trials.

Boot sequence
-------------

1. tn-u-boot-fw-env resolves the parent MMC disk of the mounted rootfs,
   including a PARTUUID-based kernel command line, and updates the device
   paths in fw_env.config without changing offsets or sizes.
2. tn-swu-health checks for upgrade_available=1 and ustate=1. A counted trial
   must actually be running the selected rootfs (A=p3, B=p4). An invalid
   environment or wrong rootfs is never confirmed or automatically rebooted.
3. During a trial, /data must be a separate writable p5 mount on the same
   disk. The check writes, fsyncs and removes a temporary probe file. Required
   services and optional command checks must also succeed continuously for
   stable_seconds (sampled every interval_seconds).
4. One fw_setenv batch clears upgrade_available and bootcount and sets
   ustate=2. Readback verifies the result. The SWUpdate daemon can then start
   and report success; ustate=3 reports a U-Boot rollback instead.

SWUpdate.service requires the health service, so it cannot install a new
update during confirmation. Do not run standalone updater commands in
parallel. Required application services must be enabled independently and
must not depend on swupdate.service, since it waits for health confirmation.

Configuration
-------------

Edit /etc/swupdate/health-check.json. Defaults check storage for 30 seconds,
retry for up to 180 seconds, and reboot a verified failed trial. No
application services or network endpoint are assumed. Add product-specific
checks before relying on this as application health confirmation, e.g.::

    "required_services": ["my-application.service"],
    "checks": [["/usr/bin/my-application-health", "--ready"]]

Commands are argv arrays, not shell snippets. Each must return zero when
healthy. Command execution is bounded by command_timeout_seconds and the
overall check deadline. Set reboot_on_failure=false to leave a failed trial
running for diagnostics without confirming it.

The data fstab entry uses nofail and bounded systemd device/mount timeouts.
This lets a failed mount reach the health service rather than trapping the
boot in emergency mode. The health service explicitly waits for the mount
attempt and treats a missing/unwritable data mount as a trial failure.

Failure handling
----------------

On failure or service timeout, tn-swu-health-reboot rechecks the saved trial
state and rootfs identity before requesting a reboot. It never clears trial
flags. With the matching U-Boot bootlimit=3 configuration, repeated failed
trials reach rollback on the fourth boot. A kernel hang before systemd, or
blocked I/O that cannot be killed, still requires a watchdog or external
reset; this package does not configure a watchdog.

A normal boot with no pending trial does not write the U-Boot environment.
Missing environment access, mismatched slots, unsupported firmware, or
configuration errors stop confirmation and prevent the updater from starting.
The environment offsets and hardware-partition selection in fw_env.config
must match U-Boot. The MMC path resolver assumes firmware and rootfs reside
on the same MMC device, as in the WIC layout.

Inspect with::

    systemctl status tn-swu-health.service
    journalctl -b -u tn-swu-health.service -u tn-swu-health-reboot.service
    fw_printenv bootslot upgrade_available bootcount bootlimit ustate

Tests
-----

Run ``python3 -m unittest discover -s tests -v`` from this directory. Tests
mock environment writes and reboots; they do not modify a real boot device.
