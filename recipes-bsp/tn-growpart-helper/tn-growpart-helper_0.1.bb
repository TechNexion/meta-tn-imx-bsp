SUMMARY = "SystemD service to expand partition size for TechNexion products"
SECTION = "devel"

LICENSE = "GPL-2.0-or-later"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/files/common-licenses/GPL-2.0-only;md5=801f80980d171dd6425610833a22dbe6"

SRC_URI += " \
    file://tn-standby.jpg \
    file://tn-growpart-helper \
    file://tn-growpart-helper_wayland.service \
    file://tn-growpart-helper_xwindow.service \
    file://tn-growpart-helper_gnome.service \
"

inherit systemd allarch

S = "${UNPACKDIR}"

SRC_URI:append:swu-double = " file://tn-growpart-helper_ab.service"

USE_WL = "${@bb.utils.contains("DISTRO_FEATURES", "wayland", "yes", "no", d)}"
USE_X11 = "${@bb.utils.contains("DISTRO_FEATURES", "x11", "yes", "no", d)}"
USE_GNOME = "${@bb.utils.contains("DISTRO", "imx-desktop-xwayland", "yes", "no", d)}"

do_install () {
    # add the jpg to /usr/share/technexion/
    install -d ${D}${datadir}/technexion
    install -m 0644 ${UNPACKDIR}/tn-standby.jpg ${D}${datadir}/technexion
    if [ "${USE_WL}" = "yes" ]; then
        install -d ${D}${systemd_unitdir}/system
        if [ "${USE_GNOME}" = "yes" ]; then
            install -m 0644 ${UNPACKDIR}/tn-growpart-helper_gnome.service ${D}${systemd_unitdir}/system/tn-growpart-helper.service
        else
            install -m 0644 ${UNPACKDIR}/tn-growpart-helper_wayland.service ${D}${systemd_unitdir}/system/tn-growpart-helper.service

        fi
    elif  [ "${USE_X11}" = "yes" ]; then
        install -d ${D}${systemd_unitdir}/system
        install -m 0644 ${UNPACKDIR}/tn-growpart-helper_xwindow.service ${D}${systemd_unitdir}/system/tn-growpart-helper.service
    fi
    install -d ${D}${sbindir}
    install -m 0755 ${UNPACKDIR}/tn-growpart-helper ${D}${sbindir}
}

do_install:append:swu-double () {
    install -d ${D}${systemd_unitdir}/system
    install -m 0644 ${UNPACKDIR}/tn-growpart-helper_ab.service \
        ${D}${systemd_unitdir}/system/tn-growpart-helper.service
}

FILES:${PN} = "${datadir}/technexion/tn-standby.jpg \
    ${sbindir}/tn-growpart-helper \
    ${systemd_unitdir}/system/tn-growpart-helper.service \
"


SYSTEMD_SERVICE:${PN} = "tn-growpart-helper.service"
RDEPENDS:${PN} = "bash util-linux e2fsprogs e2fsprogs-resize2fs cloud-utils-growpart"
RDEPENDS:${PN}:ubuntu = "bash e2fsprogs cloud-utils-growpart"
