# Source from the repository root. No credentials are required for local builds.
if [ -f ./local.android.sh ]; then
  . ./local.android.sh
fi
SDK_ROOT=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
if [ -n "$SDK_ROOT" ]; then
  ANDROID_JAR="$SDK_ROOT/platforms/android-35/android.jar"
  BUILD_TOOLS="$SDK_ROOT/build-tools/${BUILD_TOOLS_VERSION:-35.0.0}"
elif [ -n "${TOOLS_DIR:-}" ]; then
  ANDROID_JAR="$TOOLS_DIR/android.jar"
  BUILD_TOOLS="$TOOLS_DIR/android-15"
  if [ -z "${JAVA_HOME:-}" ]; then
    for home in "$TOOLS_DIR"/jdk-*/Contents/Home; do
      if [ -x "$home/bin/java" ]; then export JAVA_HOME="$home"; break; fi
    done
  fi
else
  echo '请设置 ANDROID_HOME，指向安装了 Platform 35 和 Build Tools 35.0.0 的 Android SDK。' >&2
  exit 1
fi
if [ ! -f "$ANDROID_JAR" ] || [ ! -d "$BUILD_TOOLS" ]; then
  echo "未找到 Android SDK 组件，请检查 $ANDROID_JAR 和 $BUILD_TOOLS" >&2
  exit 1
fi
export PATH="${JAVA_HOME:+$JAVA_HOME/bin:}$BUILD_TOOLS:$PATH"
