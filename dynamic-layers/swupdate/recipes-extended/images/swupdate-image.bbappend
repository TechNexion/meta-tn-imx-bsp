# remove unneeded technexion packagegroups
IMAGE_INSTALL:remove = "packagegroup-tn-tools packagegroup-tn-voicehat packagegroup-tn-wlan packagegroup-tn-vizionsdk sysvinit"

ROOTFS_POSTPROCESS_COMMAND:append = " remove_swu_unmanaged_network;"

remove_swu_unmanaged_network() {
    rm -f ${IMAGE_ROOTFS}/usr/lib/systemd/network/10-ethernet-unmanaged.network
}

IMAGE_INSTALL:append = " \
    ${@bb.utils.contains('SWUPDATE_INIT', 'tiny', 'virtual/initscripts-swupdate', 'initscripts systemd', d)} \
    swupdate-progress \
    swupdate-client \
    swupdate-tools-ipc \
    u-boot-fw-utils \
    tn-fw-env-config \
    tn-u-boot-fw-env \
    udev-rules-imx \
    udev \
    firmware-imx-sdma-imx7d \
"

DISTRO_FEATURES:remove = "irda alsa bluetooth wifi nfs 3g ptest bluez bluez5 vulkan optee pulseaudio multiarch \
                        acl argp ext2 pcmcia usbgadget xattr zeroconf pci jailhouse virtualization \
                        packagegroup-tn-tools packagegroup-tn-wlan xen xen-tools apt dpkg"

IMAGE_FSTYPES:remove = "ext4 wic.md5sum wic.xz wic.bz2"
IMAGE_FSTYPES = "cpio.gz.u-boot"

# Only VIZIONEDGE's MESOS A/B recovery uses the RAM-rootfs repair policy.
TN_VIZIONEDGE_RECOVERY = "${@'1' if d.getVar('MACHINE') == 'mesos-imx95' and d.getVar('SWU_TARGET_IMAGE') == 'tn-image-vizionedge' and 'swu-double' in (d.getVar('OVERRIDES') or '').split(':') else '0'}"
IMAGE_INSTALL:append = " ${@'tn-vizionedge-recovery systemd systemd-conf systemd-networkd kernel-modules' if d.getVar('TN_VIZIONEDGE_RECOVERY') == '1' else ''}"
ROOTFS_POSTPROCESS_COMMAND:append = " ${@'tn_recovery_network_policy;' if d.getVar('TN_VIZIONEDGE_RECOVERY') == '1' else ''}"

tn_recovery_network_policy () {
    for unit in tn-swu-health.service tn-swu-health-reboot.service tn-u-boot-fw-env.service; do
        ln -sf /dev/null ${IMAGE_ROOTFS}${sysconfdir}/systemd/system/$unit
    done
}

python () {
    if d.getVar('TN_VIZIONEDGE_RECOVERY') == '1':
        if d.getVar('SWUPDATE_INIT') == 'tiny' or 'systemd' not in (d.getVar('DISTRO_FEATURES') or '').split():
            bb.fatal('VIZIONEDGE A/B recovery requires systemd and SWUPDATE_INIT other than tiny')
}
