# Redirect the legacy GStreamer common submodule before gitsm downloads it.
# Preserve nnshark's pinned gitlink b64f03f6090245624608beb5d2fff335e23a01c0.
PREMIRRORS:prepend = " \
    gitsm://anongit.freedesktop.org/gstreamer/common gitsm://github.com/GStreamer/common.git;protocol=https \n \
"
