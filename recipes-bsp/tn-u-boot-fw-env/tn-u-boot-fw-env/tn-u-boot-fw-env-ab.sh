#!/bin/sh
# SPDX-License-Identifier: MIT
# Resolve the mounted rootfs, including root=PARTUUID=..., not cmdline mmc names.
set -eu

# Raw output avoids column padding becoming part of the sysfs path.
root_id=$(findmnt -rn -o MAJ:MIN --mountpoint /)
root_block=$(readlink -f "/sys/dev/block/$root_id")
test -f "$root_block/partition" || {
    echo "A/B rootfs is not a block-device partition" >&2
    exit 1
}
disk=$(basename "$(dirname "$root_block")")
case "$disk" in
    mmcblk[0-9]*) ;;
    *) echo "Unsupported A/B boot disk: $disk" >&2; exit 1 ;;
esac

# Preserve environment offsets, sizes and optional eMMC hardware partitions.
# Reject unknown device configurations rather than guessing where to write.
config=/etc/fw_env.config
temporary=$(mktemp /etc/fw_env.config.XXXXXX)
trap 'rm -f "$temporary"' EXIT HUP INT TERM
awk -v disk="/dev/$disk" '
    /^[[:space:]]*#/ || NF == 0 { print; next }
    {
        if ($1 !~ /^\/dev\/mmcblk[0-9]+(boot[01])?$/ || NF < 3) {
            invalid = 1; next
        }
        suffix = ""
        if ($1 ~ /boot[01]$/) suffix = substr($1, length($1) - 4)
        $1 = disk suffix
        entries++
        print
    }
    END { if (invalid || !entries) exit 1 }
' "$config" > "$temporary"
chmod 0644 "$temporary"
if ! cmp -s "$config" "$temporary"; then
    mv "$temporary" "$config"
fi
