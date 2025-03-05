STARBOARD_SRC_URI ?= "${CMF_GIT_ROOT}/rdk/components/generic/cobalt;protocol=${CMF_GIT_PROTOCOL};branch=master"

# Feb 9, 2023
STARBOARD_SRCREV ?= "${@bb.utils.contains('DISTRO_FEATURES', 'cobalt-24', '293b1f15c324aa40d029f2f167660916be9037bd', '161a9ef1c3ccf9f7ccd57fcde7ef8a229938334f', d)}"
STARBOARD_LICENSE_URI ?= "file://../starboard/LICENSE;md5=3b83ef96387f14655fc854ddc3c6bd57"

# 25.lts.dev. Jan 16, 2025
STARBOARD_SRCREV_25 = "13b219971e6c2f3acd7c722a9f3635d85d97193f"
