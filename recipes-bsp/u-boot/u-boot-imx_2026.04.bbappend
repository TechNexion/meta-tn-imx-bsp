FILESEXTRAPATHS:prepend := "${THISDIR}/files:"

# Capsule authentication generates an ESL using cert-to-efi-sig-list.
DEPENDS += "efitools-native"
SRC_URI += "file://0001-efi-loader-order-capsule-key-after-esl.patch"
