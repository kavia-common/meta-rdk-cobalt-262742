SUMMARY = "Build Evergreen Cobalt Core library from source code. Use for debug and development puroposes."
HOMEPAGE = "https://cobalt.dev"

LICENSE = "BSD-3-Clause & Apache-2.0-with-LLVM-exception"
LIC_FILES_CHKSUM = " \
    file://LICENSE;md5=0fca02217a5d49a14dfe2d11837bb34d \
"

inherit features_check
REQUIRED_DISTRO_FEATURES = "cobalt-25"

TOOLCHAINS_DIR = "starboard-toolchains"
CLANG_BUILD_REVISION = "17-init-8029-g27f27d15-3"
CLANG_BUILD_SUBDIR = "${TOOLCHAINS_DIR}/x86_64-linux-gnu-clang-chromium-${CLANG_BUILD_REVISION}"

SRC_URI  = "git://github.com/youtube/cobalt.git;protocol=https;name=cobalt;branch=25.lts.stable"
SRC_URI += "https://commondatastorage.googleapis.com/chromium-browser-clang/Linux_x64/clang-llvmorg-${CLANG_BUILD_REVISION}.tgz;subdir=${CLANG_BUILD_SUBDIR};name=clang"
SRC_URI += "file://25/0006-Use-certifi-to-tell-urllib-where-to-find-CA-file-397.patch"

SRC_URI[clang.sha256sum] = "1ac590c011158940037ce9442d4bf12943dc14a7ddaab6094e75a8750b47b861"

PR = "20"
SRCREV_cobalt = "25.lts.${PR}"
do_fetch[vardeps] += " SRCREV_FORMAT SRCREV_cobalt"

DEPENDS  = "ninja-native bison-native openssl-native gn-native ccache-native"
DEPENDS += " python3-six-native python3-urllib3-native"

S = "${WORKDIR}/git"

inherit python3native pkgconfig breakpad-wrapper

BREAKPAD_BIN = "lib*.so*"

SB_VERSION = "16"
COBALT_ARCH_arm = "arm-${@bb.utils.contains('TUNE_FEATURES', 'callconvention-hard', 'hardfp', 'softfp', d)}"
COBALT_ARCH_aarch64 = "arm64"
COBALT_PLATFORM ?= "evergreen-${COBALT_ARCH}"
COBALT_BUILD_TYPE ?= "${@bb.utils.contains('DISTRO_FEATURES', 'cobalt-qa', 'qa', 'gold', d)}"
COBALT_APP_DIR = "/content/data/app/cobalt"

PACKAGECONFIG ?= "use_system_certs ${COBALT_BUILD_TYPE}"
PACKAGECONFIG[use_system_certs] = ""
PACKAGECONFIG[qa]               = ",,nodejs-native,"
PACKAGECONFIG[gold]             = ""

GN_ARGS_EXTRA ?= ""
GN_ARGS_EXTRA_append = " sb_api_version=${SB_VERSION}"

libdir = "${datadir}${COBALT_APP_DIR}/lib"

export _STARBOARD_TOOLCHAINS_DIR_KEY = "${WORKDIR}/${TOOLCHAINS_DIR}"
export NINJA_STATUS='%p '
export PYTHONPATH="${S}"
export CCACHE_COMPILERCHECK = "%compiler% -v"

do_unpack_extra() {
    bbnote "Update toolchain build revision"
    echo -n ${CLANG_BUILD_REVISION} > ${WORKDIR}/${CLANG_BUILD_SUBDIR}/cr_build_revision
}
addtask unpack_extra after do_unpack before do_patch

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
}

do_compile[progress] = "percent"
do_compile() {
    ninja -C out/${COBALT_PLATFORM}_${COBALT_BUILD_TYPE} cobalt
}

do_install() {
    install -d ${D}${datadir}${COBALT_APP_DIR}/lib/
    cp -arv --no-preserve=ownership out/${COBALT_PLATFORM}_${COBALT_BUILD_TYPE}/content ${D}${datadir}${COBALT_APP_DIR}/
    cp -arv --no-preserve=ownership out/${COBALT_PLATFORM}_${COBALT_BUILD_TYPE}/libcobalt.so ${D}${datadir}${COBALT_APP_DIR}/lib/

    if ${@bb.utils.contains('PACKAGECONFIG', 'use_system_certs', 'true', 'false', d)}; then
        # use system provided certs
        rm -rf ${D}${datadir}${COBALT_APP_DIR}/content/ssl/certs
        mkdir -p ${D}${datadir}${COBALT_APP_DIR}/content/ssl/
        ln -s /etc/ssl/certs ${D}${datadir}${COBALT_APP_DIR}/content/ssl/certs
    fi
}

FILES_${PN}  = "${datadir}${COBALT_APP_DIR}/content/*"
FILES_${PN} += "${datadir}${COBALT_APP_DIR}/lib/libcobalt.so"
FILES_${PN}-dbg += "${datadir}${COBALT_APP_DIR}/lib/.debug/libcobalt.so"
FILES_SOLIBSDEV = ""

INSANE_SKIP_${PN} += "dev-so"
INSANE_SKIP_${PN}-dbg += "dev-so"

PROVIDES = "virtual/cobalt-evergreen"
RPROVIDES_${PN} = "virtual/cobalt-evergreen"
