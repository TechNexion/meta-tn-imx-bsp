FILESEXTRAPATHS:prepend:tn-camera := "${THISDIR}/file:"

SRC_URI:append:tn-camera = " file://tn-camera.cfg"
SRCBRANCH:tn-camera = "tn-imx_6.18.54_2.2.0-next"
LINUX_IMX_SRC:tn-camera = "git://github.com/TechNexion/linux-tn-imx.git;protocol=https;nobranch=1;branch=${SRCBRANCH}"
SRCREV:tn-camera = "36011017b4ac8983c62a16952b172ad0c42069dd"

