SRC="$1"; NAME="$2"; OUT="$3"; TASK="$4"; VEROVR="$5"; GUSER="$6"; GKEY="$7"; LOGDIR="$8"
# mppb-build-marker
mkdir -p "$LOGDIR" "$OUT" 2>/dev/null || exit 1
LOG="$LOGDIR/build.log"
ST="$LOGDIR/status.txt"
: > "$LOG"
echo RUNNING > "$ST"
exec >>"$LOG" 2>&1
termux-wake-lock 2>/dev/null
fail() { echo; echo "ERROR: $*"; echo "FAILED|$*" > "$ST"; termux-wake-unlock 2>/dev/null; exit 1; }
trap 'fail cancelled' TERM INT HUP
T0=$(date +%s)

command -v java >/dev/null 2>&1 || fail "Toolchain missing. Run Install toolchain first."
[ -d "$SRC" ] || fail "Cannot read project folder: $SRC (run termux-setup-storage in Termux)"
[ -d "$PREFIX/lib/jvm/java-21-openjdk" ] && export JAVA_HOME="$PREFIX/lib/jvm/java-21-openjdk"
export ANDROID_HOME="$HOME/android-sdk" ANDROID_SDK_ROOT="$HOME/android-sdk"
export GITHUB_ACTOR="${GUSER:-local}" GITHUB_TOKEN="${GKEY:-local}"
export GRADLE_OPTS="-Dorg.gradle.native=false -Xmx512m"
java -version 2>&1 | head -1
"$PREFIX/bin/aapt2" version >/dev/null 2>&1 || fail "aapt2 cannot run: $("$PREFIX/bin/aapt2" version 2>&1 | head -1 | cut -c1-140). Tap Install toolchain to upgrade Termux packages."

WORK="$HOME/mpp-work/$NAME"
mkdir -p "$WORK"
echo "== Sync $SRC -> $WORK"
if command -v rsync >/dev/null 2>&1; then
  rsync -rt --delete \
    --filter='- /.git' --filter='- /.gradle' --filter='- /build' --filter='- /*/build' --filter='- /*/*/build' \
    --filter='- .kotlin' --filter='- .cxx' \
    "$SRC"/ "$WORK"/ || fail "sync failed"
else
  cp -rf "$SRC"/. "$WORK"/ || fail "copy failed"
fi
[ -f "$WORK/gradlew" ] || fail "gradlew not found in project root"
sed -i 's/\r$//' "$WORK/gradlew"
chmod +x "$WORK/gradlew"

GH="$HOME/.gradle"
GP="$GH/gradle.properties"
mkdir -p "$GH"
touch "$GP"
sed -i '/^# >>> mpp-builder/,/^# <<< mpp-builder/d' "$GP"
{
  echo "# >>> mpp-builder"
  echo "org.gradle.jvmargs=-Xmx2g -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8 -Dorg.gradle.native=false"
  echo "org.gradle.vfs.watch=false"
  echo "org.gradle.workers.max=2"
  echo "org.gradle.daemon.idletimeout=900000"
  echo "kotlin.compiler.execution.strategy=in-process"
  echo "android.aapt2FromMavenOverride=$PREFIX/bin/aapt2"
  [ -n "$GUSER" ] && echo "gpr.user=$GUSER"
  [ -n "$GKEY" ] && echo "gpr.key=$GKEY"
  echo "# <<< mpp-builder"
} >> "$GP"
chmod 600 "$GP"

cd "$WORK" || fail "cannot enter $WORK"
echo "== Preflight"
PV="$(grep -oE 'app\.morphe\.patches"\) *version *"[0-9A-Za-z.-]+' "$WORK/settings.gradle.kts" 2>/dev/null | grep -oE '[0-9][0-9A-Za-z.-]*$' | head -n1)"
if [ -n "$PV" ] && command -v curl >/dev/null 2>&1; then
  if [ -z "$GUSER" ] || [ -z "$GKEY" ]; then
    fail "GitHub username and token (read:packages) are required. Fill the GitHub Packages card."
  fi
  echo "token scopes: $(curl -sI -m 20 -H "Authorization: Bearer $GKEY" https://api.github.com/user | grep -i '^x-oauth-scopes' | tr -d '\r')"
  PRC="$(curl -s -m 30 -o /dev/null -w '%{http_code}' -u "$GUSER:$GKEY" "https://maven.pkg.github.com/MorpheApp/registry/app/morphe/patches/app.morphe.patches.gradle.plugin/$PV/app.morphe.patches.gradle.plugin-$PV.pom")"
  echo "Morphe plugin $PV on GitHub Packages: HTTP $PRC"
  case "$PRC" in
    200) ;;
    000) fail "Cannot reach maven.pkg.github.com (network or ISP block). Try a VPN or DPI bypass." ;;
    401) fail "GitHub rejected the token (HTTP 401). Use a classic token with read:packages (fine-grained tokens do not work for packages) and the username that owns it." ;;
    403) fail "Token cannot read packages (HTTP 403). Add the read:packages scope." ;;
    *) echo "Unexpected status $PRC, continuing" ;;
  esac
fi

MARK="$WORK/.mpp-mark"
touch "$MARK"
sleep 1
EXTRA=""
[ -n "$VEROVR" ] && EXTRA="-Pversion=$VEROVR"
echo "== ./gradlew $TASK $EXTRA"
./gradlew $TASK $EXTRA --console=plain
RC=$?
if [ $RC -ne 0 ]; then
  WHY="$(grep -m1 -A4 'What went wrong' "$LOG" | tail -n +2 | tr '\n' ' ' | cut -c1-280)"
  fail "Gradle failed (exit $RC). $WHY"
fi

MPP="$(find "$WORK" -path '*/build/libs/*.mpp' -newer "$MARK" 2>/dev/null | xargs -r ls -t 2>/dev/null | head -n1)"
if [ -z "$MPP" ]; then
  MOD="$(printf '%s' "$TASK" | awk '{print $1}' | sed -E 's/:[^:]+$//; s#^:##; s#:#/#g')"
  MPP="$(ls -t "$WORK/$MOD"/build/libs/*.mpp 2>/dev/null | head -n1)"
  [ -n "$MPP" ] && echo "(no new file; build was up to date)"
fi
[ -n "$MPP" ] || fail "Build finished but no .mpp was found"

BASE="$(basename "$MPP" .mpp)"
VER="$(printf '%s' "$BASE" | sed -E 's/^.*-([0-9][^ ]*)$/\1/')"
DEST="$OUT/$NAME-$VER.mpp"
cp -f "$MPP" "$DEST" || fail "cannot write $DEST"
echo "== Built $(basename "$MPP") ($(du -h "$DEST" | cut -f1))"
echo "== Done in $(( $(date +%s) - T0 ))s"
echo "SUCCESS|$DEST" > "$ST"
termux-wake-unlock 2>/dev/null
