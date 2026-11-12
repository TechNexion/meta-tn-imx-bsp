SUMMARY = "VIZIONEDGE eth0 DHCP configuration for systemd-networkd"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

inherit allarch

S = "${UNPACKDIR}"

SRC_URI = "file://50-vizionedge-eth0.network"
RDEPENDS:${PN} = "systemd-networkd"

do_install () {
    install -d ${D}${sysconfdir}/systemd/network
    install -m 0644 ${UNPACKDIR}/50-vizionedge-eth0.network \
        ${D}${sysconfdir}/systemd/network/50-vizionedge-eth0.network
}

FILES:${PN} = "${sysconfdir}/systemd/network/50-vizionedge-eth0.network"
CONFFILES:${PN} = "${sysconfdir}/systemd/network/50-vizionedge-eth0.network"
