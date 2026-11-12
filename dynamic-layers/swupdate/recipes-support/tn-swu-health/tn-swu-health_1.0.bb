SUMMARY = "Confirm SWUpdate A/B trial boots after storage and application health checks"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

SRC_URI = " \
    file://tn-swu-health \
    file://health-check.json \
    file://tn-swu-health.service \
    file://tn-swu-health-reboot.service \
    file://health-check.conf \
"

inherit allarch systemd features_check
REQUIRED_DISTRO_FEATURES = "systemd"

RDEPENDS:${PN} = "python3-core python3-json libubootenv-bin tn-u-boot-fw-env tn-fw-env-config"
SYSTEMD_SERVICE:${PN} = "tn-swu-health.service"
CONFFILES:${PN} = "${sysconfdir}/swupdate/health-check.json"
FILES:${PN} += "${systemd_system_unitdir}"

do_install () {
    install -d ${D}${sbindir} ${D}${sysconfdir}/swupdate
    install -m 0755 ${UNPACKDIR}/tn-swu-health ${D}${sbindir}/tn-swu-health
    install -m 0644 ${UNPACKDIR}/health-check.json ${D}${sysconfdir}/swupdate/
    install -d ${D}${systemd_system_unitdir}/swupdate.service.d
    install -m 0644 ${UNPACKDIR}/health-check.conf ${D}${systemd_system_unitdir}/swupdate.service.d/
    for unit in tn-swu-health.service tn-swu-health-reboot.service; do
        install -m 0644 ${UNPACKDIR}/$unit ${D}${systemd_system_unitdir}/$unit
        sed -i 's|@SBINDIR@|${sbindir}|g' ${D}${systemd_system_unitdir}/$unit
    done
}
