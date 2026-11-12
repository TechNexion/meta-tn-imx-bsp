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

ROOTFS_POSTPROCESS_COMMAND:append = " tn_vizionedge_bind_mounts;"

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

IMAGE_FSTYPES:append:swu = " ext4.gz"
IMAGE_INSTALL:append:swu = " swupdate"
WKS_FILE:swu = "tn-swu-double-imx-boot-bootpart.wks.in"

export IMAGE_BASENAME = "tn-image-vizionedge"
