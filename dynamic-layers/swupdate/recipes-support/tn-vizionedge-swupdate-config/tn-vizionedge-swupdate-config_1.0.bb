SUMMARY = "VIZIONEDGE local IPC-only SWUpdate startup configuration"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

inherit allarch

S = "${UNPACKDIR}"

SRC_URI = "file://99-vizionedge-ipc-only"
RDEPENDS:${PN} = "swupdate swupdate-ipc"

do_install () {
    install -d ${D}${sysconfdir}/swupdate/conf.d
    install -m 0644 ${UNPACKDIR}/99-vizionedge-ipc-only \
        ${D}${sysconfdir}/swupdate/conf.d/99-vizionedge-ipc-only
}

FILES:${PN} = "${sysconfdir}/swupdate/conf.d/99-vizionedge-ipc-only"
CONFFILES:${PN} = "${sysconfdir}/swupdate/conf.d/99-vizionedge-ipc-only"
