VIZIONEDGE independent Web recovery (MESOS i.MX95)
==================================================

Normal tn-image-vizionedge remains IPC-only. Its swu-double MESOS WIC now
contains an independent kernel, both MESOS DTBs and a RAM recovery image.
There is no stored SWU partition and recovery never formats /data.
Linux button handling belongs to the camera application and is not added.
The U-Boot GPIO button still requires its pin, polarity and hold duration.

Layout and scope
----------------

The GPT partition numbers stay p1=boot_a, p2=boot_b, p3=root_a,
p4=root_b, p5=data. /data remains last and can grow. Before p1:

* imx-boot stays at the machine's normal raw offset.
* 8--50 MiB: recovery kernel (42 MiB maximum).
* 50--52 MiB: V1300 DTB; 52--54 MiB: V1600 DTB.
* 54--160 MiB: legacy U-Boot wrapped recovery cpio.gz (106 MiB maximum).
* p1 begins at 160 MiB, rather than the old A/B layout's 8 MiB.

WIC fixed sizes reject oversized recovery artifacts. Raw padding is
materialized before bmap generation. U-Boot refuses recovery on the old
8-MiB layout, on unknown DTB selection, and when sec_boot=yes. AHAB signed
recovery boot requires a separate signed-container design; this raw layout
must not bypass secure boot.

Only MESOS swu-double VIZIONEDGE selects this layout. Other images and
swu-single retain their existing layouts. The MESOS U-Boot source environment adds the
manual recovery entry and fallback when boot commands return without a
kernel handoff. A kernel hang after handoff still needs watchdog/reset;
this change does not add a watchdog or guarantee automatic detection of
both slots failing after handoff.

Build
-----

Use the existing MESOS swu-double configuration, with::

    SWU_TARGET_IMAGE = "tn-image-vizionedge"
    SWU_TARGET_BLOCK_DEVICE = "mmcblk0"

Build::

    bitbake swupdate-image
    bitbake tn-image-vizionedge
    bitbake update-image

Recovery is built by bitbake swupdate-image. tn-image-vizionedge WIC depends on
swupdate-image:do_image_complete and consumes its cpio.gz.u-boot artifact.
There is no additional recovery image recipe or BBCLASSEXTEND variant.
The swupdate-image append enables the RAM-rootfs repair policy only for
MESOS swu-double with SWU_TARGET_IMAGE = "tn-image-vizionedge". This recovery
requires systemd and SWUPDATE_INIT other than tiny.

The U-Boot changes live directly in board/technexion/mesos-imx95/mesos-imx95.env
in /home/workspace/freescale/uboot-imx-edm, not in a layer patch. Publish that
source change and point the build at its revision before building firmware;
the default remote SRC_URI does not consume local source edits automatically.
No dependency on update-image is introduced; no SWU archive is embedded.
The updater and recovery must use the same SWU_TARGET_BLOCK_DEVICE.
Recovery includes kernel modules from the same build for network drivers.
The WIC and recovery artifact sizes must be checked during the real build.

This is a NEW disk layout. Ordinary SWU updates do not move partitions or
install the raw recovery area. Deploy the new complete WIC with the updated
U-Boot using the normal manufacturing flow; back up data first since full
WIC flashing overwrites it. This is not an in-place partition migration.

An existing persistent U-Boot environment may override compiled defaults.
After deploying the matching firmware/layout, inspect printenv and explicitly
refresh the changed commands if old definitions remain::

    env default recovery_boot ab_bootcmd altbootcmd
    saveenv

Do not reset the entire environment or slot/trial variables just to refresh
commands. Recovery uses the existing board-selected fdtfile (V1300/V1600).

Operation
---------

At the U-Boot prompt::

    setenv bootslot singlerescue
    boot

This need not save the rescue request persistently. altbootcmd also honors
singlerescue, even when a previous trial has reached its boot limit.

Recovery obtains eth0 IPv4 via DHCP (with IPv4 link-local enabled). Open
http://DEVICE_IP:8080 and upload the matching signed A/B SWU. Recovery always
selects stable,copy1 and repairs A; it does not infer an inactive slot from
its RAM rootfs. The Web UI must not be used to request a different software
selection. The SWU must target the configured physical disk and preserve
B and /data, as the normal generated A/B template does.

A boot-partition PARTUUID passed by U-Boot identifies the disk without
assuming U-Boot/Linux MMC indices agree. Recovery validates that disk,
partition devices, raw-area boundary and environment configuration. It
rejects mounted A targets but does not require intact FAT/ext4 superblocks.
It never mounts /data, runs normal A/B health confirmation, or starts
Suricatta. The normal health/environment services are masked in recovery
only; their packages may still be present via SWUpdate dependencies.

On successful install, the signed SWU sets bootslot=a, upgrade_available=1,
bootcount=0 and ustate=1. Use Restart system after SWUPDATE successful;
the existing global postupdatecmd supplies reboot, while run-postupdate=false
keeps Web uploads manual. Linux A then performs the normal health check.
If validation/install fails, remain in recovery and inspect logs; do not
force confirmation. A bad GPT or unreadable U-Boot environment requires
external recovery; this image does not guess environment offsets or repair
partition tables.

Validation before deployment
----------------------------

A/B health-check host tests::

    python3 -m unittest discover -s dynamic-layers/swupdate/recipes-support/tn-swu-health/tests -v

Board validation still required: both hardware DTBs, DHCP and Web access,
manual singlerescue with/without a saved environment, normal A/B boots,
signed SWU install into A, invalid signature rejection, /data preservation,
reboot/health confirmation, and interruption during repair. Check the built
recovery contains the correct key and that its service masks and drop-in override are
present. No physical button handling is implemented without hardware details.
