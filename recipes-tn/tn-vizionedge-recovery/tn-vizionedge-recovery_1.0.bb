SUMMARY = "MESOS independent SWUpdate Web recovery startup"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"
PACKAGE_ARCH = "${MACHINE_ARCH}"
S = "${UNPACKDIR}"
SWU_TARGET_BLOCK_DEVICE ?= "mmcblk0"
SRC_URI = "file://09-swupdate-args file://99-recovery-args file://swupdate.service file://50-recovery-eth0.network file://health-check.conf"
RDEPENDS:${PN} = "swupdate swupdate-www libubootenv-bin tn-fw-env-config util-linux-blkid util-linux-findmnt coreutils systemd-networkd"

do_install () {
    install -d ${D}${sysconfdir}/swupdate/conf.d ${D}${sysconfdir}/systemd/system ${D}${sysconfdir}/systemd/network
    install -m 0644 ${UNPACKDIR}/09-swupdate-args ${D}${sysconfdir}/swupdate/conf.d/
    sed -i 's|@TARGET_DISK@|${SWU_TARGET_BLOCK_DEVICE}|g' ${D}${sysconfdir}/swupdate/conf.d/09-swupdate-args
    install -m 0644 ${UNPACKDIR}/99-recovery-args ${D}${sysconfdir}/swupdate/conf.d/
    install -m 0644 ${UNPACKDIR}/swupdate.service ${D}${sysconfdir}/systemd/system/
    sed -i 's|@LIBDIR@|${libdir}|g' ${D}${sysconfdir}/systemd/system/swupdate.service
    install -m 0644 ${UNPACKDIR}/50-recovery-eth0.network ${D}${sysconfdir}/systemd/network/
    install -d ${D}${sysconfdir}/systemd/system/swupdate.service.d
    install -m 0644 ${UNPACKDIR}/health-check.conf ${D}${sysconfdir}/systemd/system/swupdate.service.d/
}
FILES:${PN} = "${sysconfdir}"
