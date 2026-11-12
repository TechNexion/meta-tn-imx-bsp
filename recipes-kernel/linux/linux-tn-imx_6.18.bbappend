FILESEXTRAPATHS:prepend := "${THISDIR}/file:"

SRC_URI:append:rescue = " \
       file://logo.ppm \
       file://rescue-fragment.cfg \
       "

SRC_URI:append = "${@bb.utils.contains('DISTRO_FEATURES', 'vizionedge', ' file://vizionedge-fragment.cfg', '', d)}"

do_kernel_localversion:append:rescue () {
    cp ${UNPACKDIR}/logo.ppm ${S}/drivers/video/logo/logo_linux_clut224.ppm
}
