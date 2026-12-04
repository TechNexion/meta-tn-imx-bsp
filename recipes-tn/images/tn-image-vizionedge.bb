SUMMARY = "TechNexion VIZIONEDGE Base Image"
DESCRIPTION = "Yocto-based Linux image for TechNexion VIZIONEDGE with GStreamer GigE Vision support, \
NNStreamer and TensorFlow Lite inference, Neutron NPU acceleration, and Podman container support."
LICENSE = "MIT"

inherit core-image tn-swu-wic

DISTRO_FEATURES += " usrmerge"

## Select Image Features
IMAGE_FEATURES += " \
    ssh-server-dropbear \
"

NNPACKAGES = " \
    nnstreamer \
    nnstreamer-tensorflow-lite \
    tensorflow-lite \
    tensorflow-lite-neutron-delegate \
    nnstreamer-edge \
"

IMAGE_INSTALL = " \
    packagegroup-core-boot \
    packagegroup-imx-security \
    packagegroup-imx-isp \
    packagegroup-fsl-gstreamer1.0 \
    packagegroup-fsl-gstreamer1.0-full \
    packagegroup-imx95-gige-camera \
    ca-certificates \
    ethtool \
    firmwared \
    gstreamer1.0-plugin-gige3 \
    gzip \
    i2c-tools \
    iproute2 iproute2-tc \
    kernel-module-kpage-ncache \
    kernel-modules \
    kmod \
    libgpiod-tools \
    media-ctl \
    os-release \
    podman \
    podman-compose \
    python3-core python3-json python3-fcntl \
    rsync \
    swupdate \
    tn-vizionedge-swupdate-config \
    systemd \
    systemd-conf \
    systemd-networkd \
    tn-vizionedge-network-config \
    tn-vizionedge-data \
    util-linux-mountpoint \
    v4l-utils \
    vizionedge-image-hooks \
    ${NNPACKAGES} \
    ${CORE_IMAGE_EXTRA_INSTALL} \
"

IMAGE_INSTALL:remove = "packagegroup-tn-tools packagegroup-tn-wlan ofono wpa-supplicant"
PACKAGE_EXCLUDE += "ofono wpa-supplicant"

ROOTFS_POSTPROCESS_COMMAND:append = " tn_vizionedge_bind_mounts; tn_vizionedge_bsp_release;"

python tn_vizionedge_bind_mounts () {
    import os

    fstab = os.path.join(d.getVar('IMAGE_ROOTFS'), 'etc', 'fstab')
    os.makedirs(os.path.dirname(fstab), exist_ok=True)
    lines = []
    if os.path.exists(fstab):
        with open(fstab) as source:
            lines = source.readlines()
    targets = ('/opt/vizionedge', '/var/lib/vizionedge')
    with open(fstab, 'w') as target:
        for line in lines:
            fields = line.split()
            if line.lstrip().startswith('#') or len(fields) < 2 or fields[1] not in targets:
                target.write(line if line.endswith('\n') else line + '\n')
        target.write('/data/vizionedge/opt /opt/vizionedge none bind,nofail,x-systemd.requires-mounts-for=/data 0 0\n')
        target.write('/data/vizionedge/lib /var/lib/vizionedge none bind,nofail,x-systemd.requires-mounts-for=/data 0 0\n')
}

# Optional literal suffix, e.g. BSP_VERSION_SUFFIX = "-dev" in local.conf.
export BSP_VERSION_SUFFIX ?= ""

tn_vizionedge_bsp_release () {
    unset BUILD_ID
    . "${IMAGE_ROOTFS}${nonarch_libdir}/os-release"
    [ -n "$BUILD_ID" ] || bbfatal "Missing BUILD_ID in rootfs os-release"
    install -d "${IMAGE_ROOTFS}${sysconfdir}/vizionedge"
    printf 'MACHINE=%s\nBSP_VERSION=%s%s\n' "${MACHINE}" "$BUILD_ID" "$BSP_VERSION_SUFFIX" > "${IMAGE_ROOTFS}${sysconfdir}/vizionedge/bsp-release"
}

IMAGE_FSTYPES:append:swu = " ext4.gz"
IMAGE_INSTALL:append:swu = " swupdate"
WKS_FILE:swu = "tn-swu-double-imx-boot-bootpart.wks.in"
WKS_FILE:swu-double:mesos-imx95 = "tn-swu-double-recovery-mesos.wks.in"
WKS_FILE_DEPENDS:append:swu-double:mesos-imx95 = " swupdate-image"
do_image_wic[depends] += "${@'swupdate-image:do_image_complete' if d.getVar('MACHINE') == 'mesos-imx95' and 'swu-double' in (d.getVar('OVERRIDES') or '').split(':') else ''}"

export IMAGE_BASENAME = "tn-image-vizionedge"

python () {
    if d.getVar('MACHINE') == 'mesos-imx95' and 'swu-double' in (d.getVar('OVERRIDES') or '').split(':'):
        if d.getVar('SWU_TARGET_IMAGE') != 'tn-image-vizionedge':
            raise bb.parse.SkipRecipe('Set SWU_TARGET_IMAGE = "tn-image-vizionedge" for the matching swupdate-image recovery configuration')
}
