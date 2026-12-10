FILESEXTRAPATHS:prepend := "${THISDIR}/files:"

SRC_URI += "file://90-power-key.conf"

do_install:append() {
    install -D -m0644 ${UNPACKDIR}/90-power-key.conf ${D}${systemd_unitdir}/logind.conf.d/90-power-key.conf
}
