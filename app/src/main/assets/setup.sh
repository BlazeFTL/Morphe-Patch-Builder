LOGDIR="$1"
mkdir -p "$LOGDIR" 2>/dev/null || exit 1
LOG="$LOGDIR/setup.log"
ST="$LOGDIR/setup-status.txt"
: > "$LOG"
echo RUNNING > "$ST"
exec >>"$LOG" 2>&1
export DEBIAN_FRONTEND=noninteractive
TMPDIR="${TMPDIR:-$PREFIX/tmp}"; mkdir -p "$TMPDIR"
termux-wake-lock 2>/dev/null
fail() { echo; echo "ERROR: $*"; echo "FAILED|$*" > "$ST"; termux-wake-unlock 2>/dev/null; exit 1; }
T0=$(date +%s)

echo "[1/3] Packages"
apt-get update -y -o Dpkg::Options::=--force-confold || fail "apt update failed"
apt-get upgrade -y -o Dpkg::Options::=--force-confold || fail "package upgrade failed"
apt-get install -y -o Dpkg::Options::=--force-confold openjdk-21 git rsync aapt2 curl unzip procps || fail "package install failed"
java -version 2>&1 | head -1
aapt2 version >/dev/null 2>&1 || fail "aapt2 cannot run: $(aapt2 version 2>&1 | head -1 | cut -c1-140)"
aapt2 version 2>&1 | head -1

echo "[2/3] Android SDK licenses"
SDK="$HOME/android-sdk"
mkdir -p "$SDK/licenses"
if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  curl -fL -o "$TMPDIR/cmdtools.zip" "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip" \
    && unzip -q -o "$TMPDIR/cmdtools.zip" -d "$SDK/cmdline-tools-tmp" \
    && rm -rf "$SDK/cmdline-tools/latest" \
    && mkdir -p "$SDK/cmdline-tools" \
    && mv "$SDK/cmdline-tools-tmp/cmdline-tools" "$SDK/cmdline-tools/latest" \
    && rm -rf "$SDK/cmdline-tools-tmp" "$TMPDIR/cmdtools.zip"
fi
if [ -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  export JAVA_HOME="${JAVA_HOME:-$PREFIX/lib/jvm/java-21-openjdk}"
  yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK" --licenses >/dev/null 2>&1
fi
if [ ! -s "$SDK/licenses/android-sdk-license" ]; then
  printf '\n24333f8a63b6825ea9c5514f83c2829b004d1fee\n8933bad161af4178b1185d1a37fbf41ea5269c55\nd56f5187479451eabf01fb78af6dfcb131a6481e\n' > "$SDK/licenses/android-sdk-license"
  echo "licenses written from fallback hashes"
fi
ls "$SDK/licenses"

echo "[3/3] Storage access"
if [ -r /storage/emulated/0 ]; then echo "shared storage OK"; else echo "WARNING: run termux-setup-storage once in Termux"; fi

echo "Done in $(( $(date +%s) - T0 ))s"
echo "SUCCESS|ready" > "$ST"
termux-wake-unlock 2>/dev/null
