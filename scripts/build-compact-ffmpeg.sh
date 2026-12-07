#!/usr/bin/env bash
# Run on Linux or WSL with Android NDK r28c, make, CMake, autotools, NASM and pkg-config.
# Usage: bash scripts/build-compact-ffmpeg.sh <archive-directory> <output-directory>
set -euo pipefail

archives=$(realpath "$1")
mkdir -p "$2"
output=$(realpath "$2")
ndk=$(realpath "${ANDROID_NDK_ROOT:?Set ANDROID_NDK_ROOT to the Linux NDK directory}")
toolchain="$ndk/toolchains/llvm/prebuilt/linux-x86_64"
jobs=${JOBS:-8}
original="$archives/ffmpeg-kit-full-gpl-8.1.9.aar"
test -f "$original"
printf '%s  %s\n' 72094919ac812598ec3f77ba2631e5b2dbd50b1daa98dfa64e9fc565f2b52ede "$original" | sha256sum -c

# Each ABI uses its own build directory because configure modifies the unpacked source.
unpack() {
    if [[ -f "$2/.unpacked" ]]; then return; fi
    mkdir -p "$2"
    tar -xf "$archives/$1.tar.gz" --strip-components=1 -C "$2"
    touch "$2/.unpacked"
}

build_abi() (
    local abi=$1 host=$2 arch=$3
    local work="$output/work/$abi" prefix="$output/work/$abi/prefix"
    mkdir -p "$work" "$prefix"
    cd "$work"
    export PATH="$toolchain/bin:$PATH"
    export CC="$toolchain/bin/$host"26-clang CXX="$toolchain/bin/$host"26-clang++
    export AR=llvm-ar RANLIB=llvm-ranlib STRIP=llvm-strip
    export CFLAGS="-Os -fPIC" CXXFLAGS="-Os -fPIC"
    export CPPFLAGS="-I$prefix/include" LDFLAGS="-L$prefix/lib"
    export PKG_CONFIG_LIBDIR="$prefix/lib/pkgconfig"
    # Android's pthread functions live in libc. Some dependency probes still pass -lpthread.
    "$AR" rc "$prefix/lib/libpthread.a"

    if [[ ! -f "$prefix/lib/libx264.a" ]]; then
        unpack x264 x264
        (
            cd x264
            ./configure --host="$host" --prefix="$prefix" --cross-prefix="$toolchain/bin/llvm-" \
                --enable-static --enable-pic --disable-cli --disable-opencl
            make -j"$jobs"
            make install
        )
    fi

    if [[ ! -f "$prefix/lib/libx265.a" ]]; then
        unpack x265 x265
        cmake -S x265/source -B x265/build -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
            -DANDROID_ABI="$abi" -DANDROID_PLATFORM=26 -DCMAKE_BUILD_TYPE=MinSizeRel \
            -DCMAKE_INSTALL_PREFIX="$prefix" -DENABLE_SHARED=OFF -DENABLE_CLI=OFF \
            -DENABLE_ASSEMBLY=OFF -DENABLE_LIBNUMA=OFF
        cmake --build x265/build --parallel "$jobs"
        cmake --install x265/build
    fi
    # x265 3.4's pkg-config generation prefixes the NDK's unwind flag twice.
    sed -i 's/ -l-l:libunwind\.a//g' "$prefix/lib/pkgconfig/x265.pc"

    if [[ ! -f "$prefix/lib/libvpx.a" ]]; then
        unpack vpx vpx
        (
            cd vpx
            ./configure --target=generic-gnu --prefix="$prefix" --disable-shared --enable-static --enable-pic \
                --disable-examples --disable-tools --disable-docs --disable-unit-tests \
                --disable-vp8-encoder --disable-vp8-decoder --disable-vp9-decoder
            make -j"$jobs"
            make install
        )
    fi

    for dependency in lame opus ogg vorbis theora amr speex; do
        if [[ -f "$prefix/.built-$dependency" ]]; then continue; fi
        unpack "$dependency" "$dependency"
        (
            cd "$dependency"
            if [[ "$dependency" == lame ]]; then cd lame; fi
            if [[ "$dependency" == theora ]]; then
                autoreconf -fi -I m4
            elif [[ ! -x configure ]]; then
                autoreconf -fi
            fi
            if [[ "$dependency" == lame ]]; then
                ./configure --host="$host" --prefix="$prefix" --disable-shared --enable-static \
                    --disable-frontend --disable-decoder --disable-gtktest
            else
                ./configure --host="$host" --prefix="$prefix" --disable-shared --enable-static \
                    --disable-extra-programs --disable-doc --disable-examples --disable-oggtest --disable-vorbistest
            fi
            make -j"$jobs"
            make install
        )
        touch "$prefix/.built-$dependency"
    done

    if [[ ! -f "$prefix/.built-aom-with-decoder" ]]; then
        unpack aom aom
        cmake -S aom -B aom/build -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
            -DANDROID_ABI="$abi" -DANDROID_PLATFORM=26 -DCMAKE_BUILD_TYPE=MinSizeRel \
            -DCMAKE_INSTALL_PREFIX="$prefix" -DAOM_TARGET_CPU=generic -DCONFIG_PIC=1 \
            -DCONFIG_AV1_DECODER=1 -DENABLE_TESTS=OFF -DENABLE_EXAMPLES=OFF \
            -DENABLE_DOCS=OFF -DENABLE_TOOLS=OFF
        cmake --build aom/build --parallel "$jobs"
        cmake --install aom/build
        touch "$prefix/.built-aom-with-decoder"
    fi

    unpack ffmpeg ffmpeg
    (
        cd ffmpeg
        if [[ ! -f .ffmpegkit-protocol ]]; then
            local upstream=ffmpeg-469e560b89a9ba4cab357d2c306c676b0c611745/android-8.1-lts/tools/protocols
            tar -xOf "$archives/engine-source.tar.gz" "$upstream/libavformat_file.c" >> libavformat/file.c
            tar -xOf "$archives/engine-source.tar.gz" "$upstream/libavutil_file.c" >> libavutil/file.c
            tar -xOf "$archives/engine-source.tar.gz" "$upstream/libavutil_file.h" >> libavutil/file.h
            sed -i '/extern const URLProtocol ff_file_protocol;/a extern const URLProtocol ff_saf_protocol;' libavformat/protocols.c
            touch .ffmpegkit-protocol
        fi
        # Keep the input formats, encoders, and graph nodes used for local file conversion.
        local decoders="h263,h264,hevc,mpeg1video,mpeg2video,mpeg4,msmpeg4v1,msmpeg4v2,msmpeg4v3,vc1,wmv1,wmv2,wmv3,flv,svq1,svq3,huffyuv,ffv1,rawvideo,mjpeg,mjpegb,prores,dnxhd,dvvideo,libaom_av1,vp6,vp6f,vp6a,vp8,vp9,av1,theora,rv10,rv20,rv30,rv40,tscc,screenpresso,utvideo,cfhd,dirac,aac,aac_latm,ac3,eac3,alac,als,amrnb,amrwb,ape,atrac3,atrac3p,cook,dca,flac,gsm,gsm_ms,mp1,mp2,mp3,mp3float,mp3adu,opus,vorbis,speex,sbc,aptx,wmav1,wmav2,wmapro,wmalossless,wavpack,tta,truehd,mlp,pcm_*,adpcm_*,gif,png,apng,bmp,tiff,targa,jpeg2000,webp,dpx,exr,pcx,qoi,pbm,pgm,pgmyuv,ppm,pam"
        local encoders="libx264,libx265,libvpx_vp9,libmp3lame,libopus,libvorbis,libtheora,libopencore_amrnb,libspeex,libaom_av1,h264_mediacodec,hevc_mediacodec,aac,ac3,eac3,mp2,wmav2,mpeg4,mpeg2video,wmv2,pcm_s16le,pcm_s16be,pcm_u8,flac,tta,wavpack,aptx,sbc,gif,mjpeg,png,apng,bmp,tiff,targa,jpeg2000,exr,dpx,pcx,ppm,pgm,pbm,qoi"
        local filters="abuffer,abuffersink,buffer,buffersink,format,aformat,null,anull,scale,aresample,fps,crop,pad,setsar,setdar,setparams,transpose,rotate,hflip,vflip,trim,atrim,split,asplit,palettegen,paletteuse,loudnorm,apad,volume,pan,adelay,setpts,asetpts,hwupload,hwdownload"
        local demuxers="mov,matroska,avi,flv,mpegts,mpegps,mpegvideo,m4v,h263,h264,hevc,vvc,asf,mxf,nut,ogg,rm,dv,ivf,yuv4mpegpipe,mp3,wav,flac,aac,ac3,eac3,amr,aiff,caf,au,tta,wv,aptx,sbc,voc,ape,mpc,mpc8,dts,loas,adts,dtshd,mlp,truehd,gif,apng,image2,*_pipe"
        local muxers="mp4,matroska,webm,mov,ipod,3gp,3g2,avi,flv,mpegts,mpeg,vob,asf,ogg,mxf,nut,f4v,h264,hevc,mp3,wav,flac,adts,opus,aiff,caf,au,ac3,eac3,mp2,amr,spx,tta,wv,aptx,sbc,voc,gif,image2,apng,webp,avif,ico,null"
        local arch_options=()
        if [[ "$abi" == x86_64 ]]; then arch_options+=(--disable-x86asm); fi
        ./configure --prefix="$prefix" --target-os=android "${arch_options[@]}" --arch="$arch" --enable-cross-compile \
            --cc="$CC" --cxx="$CXX" --ar="$AR" --ranlib="$RANLIB" --strip="$STRIP" \
            --pkg-config-flags=--static --enable-pic --enable-small --enable-shared --disable-static \
            --disable-autodetect --disable-programs --disable-doc --disable-debug --disable-network \
            --disable-encoders --disable-decoders --disable-filters --disable-bsfs --disable-indevs --disable-outdevs \
            --disable-muxers --disable-demuxers --enable-muxer="$muxers" --enable-demuxer="$demuxers" \
            --enable-decoder="$decoders" --enable-encoder="$encoders" --enable-filter="$filters" \
            --enable-bsf=h264_mp4toannexb,hevc_mp4toannexb,aac_adtstoasc,extract_extradata,opus_metadata,vp9_superframe,vp9_superframe_split,av1_frame_merge,mjpeg2jpeg \
            --enable-jni --enable-mediacodec --enable-zlib --enable-version3 --enable-gpl \
            --enable-libx264 --enable-libx265 --enable-libvpx --enable-libmp3lame --enable-libopus \
            --enable-libvorbis --enable-libtheora --enable-libopencore-amrnb --enable-libspeex --enable-libaom \
            --extra-cflags="-Os -I$prefix/include" --extra-ldflags="-L$prefix/lib -Wl,-z,max-page-size=16384" \
            --extra-libs=-lc++
        make -j"$jobs"
        make install
    )
    local native="$output/native/$abi"
    mkdir -p "$native"
    "$STRIP" --strip-unneeded -o "$native/libc++_shared.so" "$toolchain/sysroot/usr/lib/$host/libc++_shared.so"
    for library in avcodec avdevice avfilter avformat avutil swresample swscale; do
        "$STRIP" --strip-unneeded -o "$native/lib$library.so" "$prefix/lib/lib$library.so"
    done
)

case "${BUILD_ABI:-all}" in
    arm64-v8a) build_abi arm64-v8a aarch64-linux-android aarch64 >"$output/arm64-v8a.log" 2>&1; exit ;;
    x86_64) build_abi x86_64 x86_64-linux-android x86_64 >"$output/x86_64.log" 2>&1; exit ;;
    package) ;;
    all)
        build_abi arm64-v8a aarch64-linux-android aarch64 >"$output/arm64-v8a.log" 2>&1 &
        arm=$!
        build_abi x86_64 x86_64-linux-android x86_64 >"$output/x86_64.log" 2>&1 &
        x86=$!
        status=0
        wait "$arm" || status=1
        wait "$x86" || status=1
        if (( status )); then tail -n 25 "$output/arm64-v8a.log" "$output/x86_64.log"; exit 1; fi
    ;;
    *) echo "Unknown ABI: $BUILD_ABI" >&2; exit 1 ;;
esac

python3 - "$original" "$output" <<'PY'
import sys
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

original, output = Path(sys.argv[1]), Path(sys.argv[2])
with ZipFile(original) as source, ZipFile(output / "ffmpeg-compact.aar", "w", ZIP_DEFLATED) as result:
    for entry in source.namelist():
        if entry.startswith("jni/"):
            if Path(entry).name in {"libc++_shared.so", "libavcodec.so", "libavdevice.so", "libavfilter.so", "libavformat.so",
                                   "libavutil.so", "libswresample.so", "libswscale.so"}:
                result.write(output / "native" / entry.removeprefix("jni/"), entry)
            elif Path(entry).name in {"libffmpegkit.so", "libffmpegkit_abidetect.so"}:
                result.writestr(entry, source.read(entry))
        else:
            result.writestr(entry, source.read(entry))
PY
