DESCRIPTION = "Example image demonstrating how to build SWUpdate compound image"

LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

inherit swupdate

SRC_URI = "\
    file://sw-description \
"

DEPENDS += "e2fsprogs-native"

SWU_TARGET_IMAGE ?= "imx-image-full"
SWU_TARGET_BLOCK_DEVICE ?= "mmcblk2"

# The SWU archive must always contain a file named sw-description.
SRC_URI:swu-double = "file://sw-ab-description"
SWUPDATE_SRC_URI_EXCLUDE:append:swu-double = " sw-ab-description"

# Match these values to the U-Boot slot-selection implementation.
SWU_AB_BOOTSLOT_A ?= "a"
SWU_AB_BOOTSLOT_B ?= "b"

# Space-separated deployed DTB filenames; existing single-DTB machines keep
# using their default. The rescue WIC still needs one default DTB.
SWU_KERNEL_DEVICETREES ?= "${SWU_DEFAULT_KERNEL_DEVICETREE}"

# Read the version from the same staged payload that SWUpdate hashes and signs.
def swu_rootfs_version(d, workdir, filename):
    import gzip
    import json
    import os
    import shlex
    import shutil
    import subprocess
    import tempfile

    with tempfile.NamedTemporaryFile(dir=workdir) as ext4:
        with gzip.open(os.path.join(workdir, filename), 'rb') as compressed:
            shutil.copyfileobj(compressed, ext4, 1024 * 1024)
        ext4.flush()
        release_path = d.getVar('nonarch_libdir') + '/os-release'
        release = subprocess.check_output(
            ['debugfs', '-R', 'cat ' + release_path, ext4.name], text=True)
    for line in release.splitlines():
        if line.startswith('BUILD_ID='):
            values = shlex.split(line[len('BUILD_ID='):])
            if len(values) == 1 and values[0]:
                suffix = d.getVar("BSP_VERSION_SUFFIX") or ""
                return json.dumps(values[0] + suffix, ensure_ascii=False)
    bb.fatal('%s has no usable BUILD_ID in %s' % (filename, release_path))

def swu_dtb_files(d, partition):
    import re

    dtbs = (d.getVar('SWU_KERNEL_DEVICETREES') or '').split()
    if not dtbs:
        bb.fatal('SWU_KERNEL_DEVICETREES must contain at least one DTB')
    entries = []
    for dtb in dict.fromkeys(dtbs):
        if not re.fullmatch(r'[A-Za-z0-9_+.-]+\.dtb', dtb):
            bb.fatal('SWU_KERNEL_DEVICETREES requires deployed DTB basenames: %s' % dtb)
        entries.append('\n'.join([
            '{',
            '    filename = "%s";' % dtb,
            '    path = "/%s";' % dtb,
            '    filesystem = "vfat";',
            '    device = "/dev/@@SWU_TARGET_BLOCK_DEVICE@@p%s";' % partition,
            '    sha256 = "$swupdate_get_sha256(%s)";' % dtb,
            '},',
        ]))
    return '\n'.join(entries)

python do_unpack:append () {
    import os

    overrides = (d.getVar('OVERRIDES') or '').split(':')
    template = 'sw-ab-description' if 'swu-double' in overrides else 'sw-description'
    with open(os.path.join(d.getVar('UNPACKDIR'), template)) as source:
        description = source.read()
    for partition in (1, 2):
        marker = '@@SWU_DTB_FILES_P%d@@' % partition
        if marker in description:
            description = description.replace(marker, swu_dtb_files(d, partition))
    os.makedirs(d.getVar('S'), exist_ok=True)
    with open(os.path.join(d.getVar('S'), 'sw-description'), 'w') as target:
        target.write(description)
}
do_unpack[vardeps] += "SWU_KERNEL_DEVICETREES"

# The class scans the single-slot template for dependencies. Include the
# variables used by the A/B template as well so changes rebuild the SWU.
do_swuimage[vardeps] += "swu_rootfs_version BSP_VERSION_SUFFIX SWU_AB_BOOTSLOT_A SWU_AB_BOOTSLOT_B SWU_KERNEL_DEVICETREES SWU_TARGET_BLOCK_DEVICE"

# The rootfs may have been built by a separate BitBake invocation.
SWU_ROOTFS_PAYLOAD = "${DEPLOY_DIR_IMAGE}/${SWU_TARGET_IMAGE}-${MACHINE}.rootfs.ext4.gz"
do_swuimage[file-checksums] += "${SWU_ROOTFS_PAYLOAD}:${@os.path.exists(d.getVar('SWU_ROOTFS_PAYLOAD'))}"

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
SWUPDATE_IMAGES ?= "Image-${MACHINE}.bin ${SWU_KERNEL_DEVICETREES} ${SWU_TARGET_IMAGE}"

SWUPDATE_IMAGES_FSTYPES[imx-image-core] = ".rootfs.ext4.gz"
SWUPDATE_IMAGES_FSTYPES[imx-image-multimedia] = ".rootfs.ext4.gz"
SWUPDATE_IMAGES_FSTYPES[imx-image-full] = ".rootfs.ext4.gz"
SWUPDATE_IMAGES_FSTYPES[tn-image-vizionedge] = ".rootfs.ext4.gz"
