inherit tn-swu-wic

IMAGE_FSTYPES:append:swu = " ext4.gz"
IMAGE_INSTALL:append:swu = " swupdate"
WKS_FILE:swu-single = "tn-swu-single-imx-boot-bootpart.wks.in"
WKS_FILE:swu-double = "tn-swu-double-imx-boot-bootpart.wks.in"

# The single-slot WKS embeds the rescue image from DEPLOY_DIR_IMAGE.
WKS_FILE_DEPENDS:append:swu-single = " swupdate-image"
do_image_wic[depends] += "${@'swupdate-image:do_image_complete' if 'swu-single' in (d.getVar('OVERRIDES') or '').split(':') else ''}"
