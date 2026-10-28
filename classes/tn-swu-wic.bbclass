# SPDX-License-Identifier: MIT
# Raw boot/rescue data must retain zero-filled blocks in the bmap. Filesystem
# free space can remain sparse, but holes inside a raw kernel leave stale data
# on previously used media when bmaptool skips them.

inherit python3native

# IMAGE_CMD runs before image.bbclass's bmap/compression conversions. A
# do_image_wic postfunc would be too late: the bmap would already exist.
IMAGE_CMD:wic:append () {
    if [ "$(basename "${WKS_FULL_PATH}")" = "tn-swu-single-imx-boot-bootpart.wks" ]; then
        tn_swu_wic_materialize_raw
    fi
}

tn_swu_wic_materialize_raw () {
    nativepython3 - "${IMGDEPLOYDIR}/${IMAGE_NAME}.wic" <<'PY'
import os
import struct
import sys

with open(sys.argv[1], 'r+b', buffering=0) as image:
    mbr = image.read(512)
    if len(mbr) != 512 or mbr[510:512] != b'\x55\xaa':
        raise SystemExit('SWU WIC: invalid MBR')
    starts = []
    for offset in range(446, 510, 16):
        entry = mbr[offset:offset + 16]
        if entry[4]:
            if entry[4] == 0xee:
                raise SystemExit('SWU WIC: expected an msdos partition table')
            starts.append(struct.unpack_from('<I', entry, 8)[0] * 512)
    if not starts or not 0 < min(starts) < os.fstat(image.fileno()).st_size:
        raise SystemExit('SWU WIC: invalid first partition offset')

    # Everything before the first table partition is raw boot/rescue data
    # (120 MiB in the current layout). Rewrite it unchanged to allocate holes,
    # including zeroes within binaries and padding read by U-Boot's mmc read.
    end = min(starts)
    position = 0
    while position < end:
        image.seek(position)
        data = image.read(min(1024 * 1024, end - position))
        if not data:
            raise SystemExit('SWU WIC: unexpected end of image')
        image.seek(position)
        view = memoryview(data)
        while view:
            written = image.write(view)
            if not written:
                raise SystemExit('SWU WIC: short write')
            view = view[written:]
        position += len(data)
    os.fsync(image.fileno())
PY
}
