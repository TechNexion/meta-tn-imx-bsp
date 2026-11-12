inherit tn-swu-wic

IMAGE_FSTYPES:append:swu = " ext4.gz"
IMAGE_INSTALL:append:swu = " swupdate"
WKS_FILE:swu-single = "tn-swu-single-imx-boot-bootpart.wks.in"
WKS_FILE:swu-double = "tn-swu-double-imx-boot-bootpart.wks.in"
