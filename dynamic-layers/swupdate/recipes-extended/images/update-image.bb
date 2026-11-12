DESCRIPTION = "Example image demonstrating how to build SWUpdate compound image"

LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

inherit swupdate

SRC_URI = "\
    file://sw-description \
"

SWU_TARGET_IMAGE ?= "imx-image-full"
SWU_TARGET_BLOCK_DEVICE ?= "mmcblk2"

# The SWU archive must always contain a file named sw-description.
SRC_URI:swu-double = "file://sw-ab-description"
SWUPDATE_SRC_URI_EXCLUDE:append:swu-double = " sw-ab-description"

# Match these values to the U-Boot slot-selection implementation.
SWU_AB_BOOTSLOT_A ?= "a"
SWU_AB_BOOTSLOT_B ?= "b"

python do_unpack:append:swu-double () {
    import os
    import shutil
    shutil.copyfile(os.path.join(d.getVar('UNPACKDIR'), 'sw-ab-description'),
                    os.path.join(d.getVar('S'), 'sw-description'))
}

# The class scans the single-slot template for dependencies. Include the
# variables used by the A/B template as well so changes rebuild the SWU.
do_swuimage[vardeps] += "SWU_AB_BOOTSLOT_A SWU_AB_BOOTSLOT_B"

python () {
    overrides = (d.getVar('OVERRIDES') or '').split(':')
    if 'swu-single' in overrides and 'swu-double' in overrides:
        bb.fatal('Select only one of swu-single and swu-double')
}


SWUPDATE_SIGNING ?= "RSA-PSS"
SWUPDATE_PRIVATE_KEY ?= "${THISDIR}/update-image/swu_priv.pem"
SWUPDATE_PASSWORD_FILE ?= "${THISDIR}/update-image/passphrase"

# images to build before building swupdate image
IMAGE_DEPENDS ?= ""

# images and files that will be included in the .swu image
SWUPDATE_IMAGES ?= "Image-${MACHINE}.bin ${SWU_DEFAULT_KERNEL_DEVICETREE} ${SWU_TARGET_IMAGE}"

SWUPDATE_IMAGES_FSTYPES[imx-image-core] = ".rootfs.ext4.gz"
SWUPDATE_IMAGES_FSTYPES[imx-image-multimedia] = ".rootfs.ext4.gz"
SWUPDATE_IMAGES_FSTYPES[imx-image-full] = ".rootfs.ext4.gz"
SWUPDATE_IMAGES_FSTYPES[tn-image-vizionedge] = ".rootfs.ext4.gz"
