# SPDX-License-Identifier: MIT
# Raw boot/rescue data must retain zero-filled blocks in the bmap. Filesystem
# free space can remain sparse, but holes inside a raw kernel leave stale data
# on previously used media when bmaptool skips them.

inherit python3native

# Put the shared mount in the rootfs itself, including the standalone ext4
# payload used by SWUpdate, rather than only in WIC's filesystem copies.
ROOTFS_POSTPROCESS_COMMAND:append:swu-double = " tn_swu_shared_data_fstab;"

python tn_swu_shared_data_fstab () {
    import os

    rootfs = d.getVar('IMAGE_ROOTFS')
    os.makedirs(os.path.join(rootfs, 'data'), exist_ok=True)
    os.makedirs(os.path.join(rootfs, 'etc'), exist_ok=True)
    fstab = os.path.join(rootfs, 'etc', 'fstab')
    lines = []
    if os.path.exists(fstab):
        with open(fstab) as source:
            lines = source.readlines()
    # Replace an existing /data entry so rerunning the hook is idempotent.
    lines = [line for line in lines if line.lstrip().startswith('#')
             or len(line.split()) < 2 or line.split()[1] != '/data']
    with open(fstab, 'w') as target:
        for line in lines:
            target.write(line if line.endswith('\n') else line + '\n')
        # Let a failed data mount reach the trial-health service rather than
        # trapping the system in emergency mode before it can retry/roll back.
        target.write('LABEL=data /data ext4 defaults,nofail,x-systemd.device-timeout=15s,x-systemd.mount-timeout=15s 0 2\n')
}

# IMAGE_CMD runs before image.bbclass's bmap/compression conversions. A
# do_image_wic postfunc would be too late: the bmap would already exist.
IMAGE_CMD:wic:append () {
    case "$(basename "${WKS_FULL_PATH}")" in
        tn-swu-single-imx-boot-bootpart.wks|tn-swu-double-recovery-mesos.wks)
            tn_swu_wic_materialize_raw ;;
    esac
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
                # GPT recovery layout: get occupied partition starts from the GPT.
                image.seek(512)
                header = image.read(92)
                if len(header) != 92 or header[:8] != b'EFI PART':
                    raise SystemExit('SWU WIC: invalid GPT header')
                entries_lba, count, size = struct.unpack_from('<QII', header, 72)
                if not 0 < count <= 4096 or not 128 <= size <= 4096:
                    raise SystemExit('SWU WIC: invalid GPT entry dimensions')
                image.seek(entries_lba * 512)
                entries = image.read(count * size)
                if len(entries) != count * size:
                    raise SystemExit('SWU WIC: truncated GPT entries')
                starts = [struct.unpack_from('<Q', entries, i * size + 32)[0] * 512
                          for i in range(count) if any(entries[i * size:i * size + 16])]
                break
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
