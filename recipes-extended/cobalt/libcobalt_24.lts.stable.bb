SUMMARY = "A high-performance, small-footprint platform that implements a subset of HTML5/CSS/JS to run applications, including the YouTube TV app"
HOMEPAGE = "https://cobalt.dev"

LICENSE = "BSD-3-Clause & Apache-2.0-with-LLVM-exception"

require starboard_revision.inc

LIC_FILES_CHKSUM = " \
    file://LICENSE;md5=0fca02217a5d49a14dfe2d11837bb34d \
    ${STARBOARD_LICENSE_URI} \
"

inherit features_check
REQUIRED_DISTRO_FEATURES = "cobalt-24"

TOOLCHAIN = "gcc"

SRC_URI  = "git://github.com/youtube/cobalt.git;protocol=https;name=cobalt;branch=24.lts.stable"
SRC_URI += "${STARBOARD_SRC_URI};protocol=${CMF_GIT_PROTOCOL};destsuffix=starboard;name=starboard;branch=24.lts.dev"
SRC_URI += "file://24/0001-Include-RDK-platforms.patch"
SRC_URI += "file://24/0004-Build-fix-for-ARM64.patch"
SRC_URI += "file://24/0005-Use-Yocto-host-toolchain.patch"
SRC_URI_append_rpi = " file://0005-changes-for-wayland.patch"
SRC_URI += "file://0006-backspace-to-esc.patch;patchdir=${WORKDIR}/starboard"

SRC_URI_remove = "file://0001-wayland-changes-cobalt24.patch"

PR = "10"
SRCREV_cobalt = "24.lts.${PR}"
SRCREV_starboard = "${STARBOARD_SRCREV}"

SRCREV_FORMAT = "cobalt_starboard"

do_fetch[vardeps] += " SRCREV_FORMAT SRCREV_cobalt SRCREV_starboard"
S = "${WORKDIR}/git"

DEPENDS += "virtual/egl essos gstreamer1.0 gstreamer1.0-plugins-base"
DEPENDS += " wpeframework wpeframework-interfaces wpeframework-clientlibraries"
DEPENDS += " ninja-native bison-native openssl-native gn-native ccache-native"
DEPENDS += " python3-six-native python3-urllib3-native"
DEPENDS += " protobuf3b-native"

RDEPENDS_${PN} += "gstreamer1.0-plugins-base-app gstreamer1.0-plugins-base-playback"

TUNE_CCARGS_remove = "-fno-omit-frame-pointer -fno-optimize-sibling-calls"

def get_cobalt_platform(d):
    target_arch = d.getVar('TARGET_ARCH', True)
    if target_arch == 'aarch64':
        return 'rdk-arm64'
    elif "rpi" in d.getVar('MACHINEOVERRIDES', True):
        return 'rdk-rpi'
    elif target_arch == 'arm':
        return 'rdk-arm'
    else:
        bb.fatal("Unsupported target architecture: {}".format(target_arch))

COBALT_PLATFORM ?= "${@get_cobalt_platform(d)}"
COBALT_BUILD_TYPE ?= "${@bb.utils.contains('DISTRO_FEATURES', 'cobalt-qa', 'qa', 'gold', d)}"

PACKAGECONFIG ?= "use_system_certs cbcs cryptography ${COBALT_BUILD_TYPE}"
PACKAGECONFIG_append = " ${@bb.utils.contains('DISTRO_FEATURES', 'opencdm', 'opencdm', '', d)}"
PACKAGECONFIG_append = " ${@bb.utils.contains('DISTRO_FEATURES', 'thunder_security_disable', '', 'securityagent', d)}"

PACKAGECONFIG[opencdm]          = "rdk_enable_ocdm=true,rdk_enable_ocdm=false,,"
PACKAGECONFIG[cbcs]             = "rdk_enable_cbcs=true,rdk_enable_cbcs=false,,"
PACKAGECONFIG[securityagent]    = "rdk_enable_securityagent=true,rdk_enable_securityagent=false,,"
PACKAGECONFIG[cryptography]     = "rdk_enable_cryptography=true,rdk_enable_cryptography=false,,"
PACKAGECONFIG[use_system_certs] = ""
PACKAGECONFIG[qa]               = ",,nodejs-native,"
PACKAGECONFIG[gold]             = ""
PACKAGECONFIG[nplb]             = ""

GN_ARGS_EXTRA ?= ""
GN_ARGS_EXTRA_append_arm = " rdk_arm_call_convention=\"${@bb.utils.contains('TUNE_FEATURES', 'callconvention-hard', 'hardfp', 'softfp', d)}\""
GN_ARGS_EXTRA_append = " ${PACKAGECONFIG_CONFARGS}"

inherit python3native pkgconfig breakpad-wrapper

BREAKPAD_BIN = "lib*.so*"

export PYTHONPATH="${S}"

do_unpack_extra() {
    bbnote "copy starboard"
    cp -ar "${WORKDIR}/starboard/src/third_party/starboard" "${S}/third_party/"
}
addtask unpack_extra after do_patch before do_configure

# Cobalt GN requires '/usr/bin/env python' to work
do_configure[prefuncs] += "setup_python_link"
setup_python_link() {
    if [ ! -e ${STAGING_BINDIR_NATIVE}/python3-native/python ]; then
      (cd ${STAGING_BINDIR_NATIVE}/python3-native && ln -s python3 python)
    fi
}

do_configure() {
    ${PYTHON} cobalt/build/gn.py -c ${COBALT_BUILD_TYPE} -p ${COBALT_PLATFORM} --overwrite_args
    echo "${GN_ARGS_EXTRA}" | tr ' ' '\n' >> out/${COBALT_PLATFORM}_${COBALT_BUILD_TYPE}/args.gn

    # Avoid using precompiled protoc binary blob
    rm -f ${S}/tools/protoc
    ln -s ${STAGING_BINDIR_NATIVE}/protoc ${S}/tools/protoc
}

do_compile[progress] = "percent"
do_compile() {
    export NINJA_STATUS='%p '
    ninja -C out/${COBALT_PLATFORM}_${COBALT_BUILD_TYPE} cobalt
}

do_install() {
    install -d ${D}${libdir}
    install -m 0755 out/${COBALT_PLATFORM}_${COBALT_BUILD_TYPE}/libcobalt.so ${D}${libdir}

    install -d ${D}${datadir}/content
    cp -arv --no-preserve=ownership out/${COBALT_PLATFORM}_${COBALT_BUILD_TYPE}/content ${D}${datadir}/

    if ${@bb.utils.contains('PACKAGECONFIG', 'use_system_certs', 'true', 'false', d)}; then
      # use system provided certs
      rm -rf ${D}${datadir}/content/data/ssl/certs
      mkdir -p ${D}${datadir}/content/data/ssl/
      ln -s /etc/ssl/certs ${D}${datadir}/content/data/ssl/certs
    fi
}

# NPLB
do_configure_append() {
    if ${@bb.utils.contains('PACKAGECONFIG', 'nplb', 'true', 'false', d)}; then
        ${PYTHON} cobalt/build/gn.py -c devel  -p ${COBALT_PLATFORM} --overwrite_args
        echo "${GN_ARGS_EXTRA}" | tr ' ' '\n' >> out/${COBALT_PLATFORM}_devel/args.gn
    fi
}
do_compile_append() {
    if ${@bb.utils.contains('PACKAGECONFIG', 'nplb', 'true', 'false', d)}; then
        export PYTHONHTTPSVERIFY=0
        ninja -C out/${COBALT_PLATFORM}_devel nplb
    fi
}
do_install_append() {
    if ${@bb.utils.contains('PACKAGECONFIG', 'nplb', 'true', 'false', d)}; then
        install -m 0755 out/${COBALT_PLATFORM}_devel/nplb ${D}${bindir}
        install -d ${D}${datadir}/content/data/test
        cp -arv --no-preserve=ownership out/${COBALT_PLATFORM}_devel/content/data/test ${D}${datadir}/content/data/
    fi
}

FILES_${PN}  = "${bindir}/*"
FILES_${PN} += "${libdir}/libcobalt.so"
FILES_${PN} += "${datadir}/content/*"

FILES_SOLIBSDEV = ""
INSANE_SKIP_${PN} += "dev-so"
INSANE_SKIP_${PN}-dbg += "dev-so"

require cobalt_rialto.inc

PACKAGES =+ "${PN}-nplb"
PROVIDES += "${PN}-nplb"
FILES_${PN}-nplb  = "${bindir}/nplb*"

PACKAGES =+ "${PN}-nplb-test-data"
PROVIDES += "${PN}-nplb-test-data"
FILES_${PN}-nplb-test-data = "${datadir}/content/data/test/*"
