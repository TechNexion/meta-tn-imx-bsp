SUMMARY = "VIZIONEDGE persistent data bind mount preparation"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"
inherit allarch

S = "${UNPACKDIR}"

SRC_URI = "file://tn-vizionedge-data.service file://prepare-data.conf"
RDEPENDS:${PN} = "systemd coreutils"

do_install () {
    install -d ${D}${systemd_system_unitdir} ${D}/opt/vizionedge ${D}/var/lib/vizionedge
    install -m 0644 ${UNPACKDIR}/tn-vizionedge-data.service ${D}${systemd_system_unitdir}/
    sed -i 's|@BINDIR@|${bindir}|g' ${D}${systemd_system_unitdir}/tn-vizionedge-data.service
    for unit in opt-vizionedge.mount var-lib-vizionedge.mount; do
        install -d ${D}${systemd_system_unitdir}/$unit.d
        install -m 0644 ${UNPACKDIR}/prepare-data.conf ${D}${systemd_system_unitdir}/$unit.d/
    done
}

FILES:${PN} = "${systemd_system_unitdir} /opt/vizionedge /var/lib/vizionedge"
