LOGDIR="$1"; OP="$2"; DEST="$3"; A1="$4"; A2="$5"; CBHOST="$6"; CBUSER="$7"; CBTOKEN="$8"; GNAME="$9"; GMAIL="${10}"
mkdir -p "$LOGDIR" 2>/dev/null || exit 1
LOG="$LOGDIR/git.log"
ST="$LOGDIR/git-status.txt"
OUT="$LOGDIR/git-out.txt"
TMP="$LOGDIR/.git-last.txt"
STF="$LOGDIR/.git-st.txt"
PLAN="$LOGDIR/git-plan.txt"
PRAW="$LOGDIR/.git-plan-raw.txt"
: > "$LOG"
rm -f "$OUT"
echo RUNNING > "$ST"
exec >>"$LOG" 2>&1
termux-wake-lock 2>/dev/null
export GIT_TERMINAL_PROMPT=0 GIT_HTTP_LOW_SPEED_LIMIT=1000 GIT_HTTP_LOW_SPEED_TIME=60 LC_ALL=C
export GIT_CEILING_DIRECTORIES="$(dirname "$DEST")"
GNAME="${GNAME:-MPP Builder}"
GMAIL="${GMAIL:-mppbuilder@localhost}"
AUTH=""
MSG="Done"
NOGIT=""

G() {
  if [ -n "$AUTH" ]; then
    git -c safe.directory='*' -c core.fileMode=false -c core.symlinks=false -c core.quotepath=false \
      -c user.name="$GNAME" -c user.email="$GMAIL" -c "http.extraHeader=$AUTH" "$@"
  else
    git -c safe.directory='*' -c core.fileMode=false -c core.symlinks=false -c core.quotepath=false \
      -c user.name="$GNAME" -c user.email="$GMAIL" "$@"
  fi
}

emit() {
  [ -z "$NOGIT" ] || return 0
  [ -d "$DEST" ] || return 0
  case "$(repo_state)" in
    none)
      printf 'PATH|%s\nNOTREPO|1\n' "$DEST" > "$OUT"
      return 0
      ;;
    broken)
      printf 'PATH|%s\nNOTREPO|1\nBROKEN|1\n' "$DEST" > "$OUT"
      return 0
      ;;
  esac
  cd "$DEST" 2>/dev/null || return 0
  {
    echo "PATH|$DEST"
    echo "BRANCH|$(G symbolic-ref --short -q HEAD 2>/dev/null)"
    echo "HEAD|$(G rev-parse --short HEAD 2>/dev/null)"
    echo "LAST|$(G log -1 --format='%h %s' 2>/dev/null | cut -c1-120)"
    echo "REMOTE|$(G remote get-url origin 2>/dev/null | sed -E 's#://[^/@ ]*@#://#')"
    EUP="$(G rev-parse --abbrev-ref --symbolic-full-name '@{u}' 2>/dev/null)" || EUP=""
    echo "UPSTREAM|$EUP"
    if [ -n "$EUP" ]; then
      ELR="$(G rev-list --left-right --count 'HEAD...@{u}' 2>/dev/null)"
      echo "AHEAD|$(printf '%s' "$ELR" | awk '{print $1}')"
      echo "BEHIND|$(printf '%s' "$ELR" | awk '{print $2}')"
    fi
    G for-each-ref --format='%(refname)' refs/heads 2>/dev/null | sed 's#^refs/heads/#L|#'
    G for-each-ref --format='%(refname)' refs/remotes/origin 2>/dev/null | sed -n 's#^refs/remotes/origin/#R|#p' | grep -v '^R|HEAD$'
    G status --porcelain=v1 -uall 2>/dev/null > "$STF"
    echo "CT|$(wc -l < "$STF" | tr -d ' ')"
    head -n 300 "$STF" | sed 's#^#C|#'
  } > "$OUT.tmp"
  mv -f "$OUT.tmp" "$OUT"
}

fail() {
  echo
  echo "ERROR: $*"
  emit
  printf 'FAILED|%s\n' "$*" > "$ST"
  termux-wake-unlock 2>/dev/null
  exit 1
}

run() {
  echo "\$ git $*" | sed -E 's#://[^/@ ]*@#://#g'
  G "$@" > "$TMP" 2>&1
  RC=$?
  sed -E -i 's#://[^/@ ]*@#://#g' "$TMP"
  cat "$TMP"
  ERR="$(grep -E '^(fatal|error|CONFLICT|remote:)' "$TMP" | tail -n 2 | tr '\n' ' ' | cut -c1-240)"
  [ -n "$ERR" ] || ERR="$(grep -v '^[[:space:]]*$' "$TMP" | tail -n 1 | cut -c1-240)"
  return $RC
}

hostof() {
  printf '%s' "$1" | sed -E 's#^[A-Za-z+.-]+://([^/@]*@)?([^/:]+).*$#\2#'
}

setauth() {
  AUTH=""
  if [ -n "$CBTOKEN" ] && [ -n "$CBHOST" ] && [ "$(hostof "$1")" = "$CBHOST" ]; then
    AUTH="Authorization: Basic $(printf '%s:%s' "$CBUSER" "$CBTOKEN" | base64 | tr -d '\n')"
  fi
}

repo_state() {
  if [ ! -e "$DEST/.git" ]; then
    echo none
    return 0
  fi
  if (cd "$DEST" 2>/dev/null && G rev-parse --git-dir >/dev/null 2>&1); then
    echo ok
  else
    echo broken
  fi
}

have_remote() {
  G show-ref --verify --quiet "refs/remotes/origin/$1"
}

default_branch() {
  DB=""
  G remote set-head origin -a >/dev/null 2>&1
  DB="$(G symbolic-ref --short -q refs/remotes/origin/HEAD 2>/dev/null | sed 's#^origin/##')"
  if [ -z "$DB" ] || ! have_remote "$DB"; then
    DB=""
    for C in main master; do
      if have_remote "$C"; then
        DB="$C"
        break
      fi
    done
  fi
  if [ -z "$DB" ]; then
    DB="$(G for-each-ref --format='%(refname)' refs/remotes/origin 2>/dev/null | sed -n 's#^refs/remotes/origin/##p' | grep -v '^HEAD$' | head -n 1)"
  fi
}

attach_branch() {
  BR="$(G symbolic-ref --short -q HEAD 2>/dev/null)"
  [ -z "$BR" ] || return 0
  default_branch
  [ -n "$DB" ] || DB="main"
  BR="$DB"
  echo "HEAD was detached. Switching to branch $BR. Files stay as they are."
  G symbolic-ref HEAD "refs/heads/$BR" || fail "Cannot switch to branch $BR."
  if have_remote "$BR"; then
    run reset -q "origin/$BR" || fail "Reset failed. $ERR"
    run branch --set-upstream-to="origin/$BR" "$BR" || true
  fi
}

gitdir_for() {
  mkdir -p "$HOME/.mpp-git"
  printf '%s/.mpp-git/%s-%s' "$HOME" "$(basename "$DEST")" "$(printf '%s' "$DEST" | cksum | cut -d' ' -f1)"
}

need_repo() {
  [ -d "$DEST" ] || fail "Folder not found: $DEST"
  cd "$DEST" 2>/dev/null || fail "Cannot open $DEST"
  [ -e .git ] || fail "Not a git repository. Link it to a remote first."
  [ "$(repo_state)" = ok ] || fail "The git link of this folder is broken. Link it again."
  setauth "$(G remote get-url origin 2>/dev/null)"
}

upstream() {
  U="$(G rev-parse --abbrev-ref --symbolic-full-name '@{u}' 2>/dev/null)" || return 0
  printf '%s' "$U"
}

op_clone() {
  URL="$A1"
  BR="$A2"
  [ -n "$URL" ] || fail "Missing repository URL"
  if [ -e "$DEST" ] && [ -n "$(ls -A "$DEST" 2>/dev/null)" ]; then
    fail "Folder already exists and is not empty: $DEST"
  fi
  mkdir -p "$(dirname "$DEST")" || fail "Cannot create $(dirname "$DEST")"
  GD="$(gitdir_for)"
  rm -rf "$GD"
  setauth "$URL"
  if [ -n "$BR" ]; then
    run clone --separate-git-dir="$GD" --branch "$BR" "$URL" "$DEST" || fail "Clone failed. $ERR"
  else
    run clone --separate-git-dir="$GD" "$URL" "$DEST" || fail "Clone failed. $ERR"
  fi
  git --git-dir="$GD" config --unset core.worktree >/dev/null 2>&1
  MSG="Cloned $(basename "$DEST")"
}

op_link() {
  URL="$A1"
  BR="$A2"
  [ -d "$DEST" ] || fail "Folder not found: $DEST"
  [ -n "$URL" ] || fail "Missing repository URL"
  cd "$DEST" 2>/dev/null || fail "Cannot open $DEST"
  setauth "$URL"
  GD="$(gitdir_for)"
  FRESH=""
  RS="$(repo_state)"
  if [ "$RS" = broken ]; then
    if [ -f .git ]; then
      echo "Removing the broken .git link file"
      rm -f .git
      RS=none
    else
      fail "This folder has a damaged .git folder. Delete it and link again."
    fi
  fi
  if [ "$RS" = none ]; then
    FRESH=1
    rm -rf "$GD"
    run init --separate-git-dir="$GD" -b main "$DEST" || fail "Init failed. $ERR"
    git --git-dir="$GD" config --unset core.worktree >/dev/null 2>&1
  elif [ -d .git ]; then
    rm -rf "$GD"
    cp -r .git "$GD" || fail "Cannot move .git into Termux storage"
    rm -rf .git
    printf 'gitdir: %s\n' "$GD" > .git
    git --git-dir="$GD" config --unset core.worktree >/dev/null 2>&1
  fi
  OLDURL="$(G remote get-url origin 2>/dev/null)"
  if [ -n "$OLDURL" ]; then
    run remote set-url origin "$URL" || fail "Cannot set remote. $ERR"
  else
    run remote add origin "$URL" || fail "Cannot add remote. $ERR"
  fi
  run fetch --prune origin || fail "Fetch failed. $ERR"
  NREM="$(G for-each-ref --format='%(refname)' refs/remotes/origin 2>/dev/null | grep -vc '/HEAD$')"
  if [ "${NREM:-0}" -eq 0 ]; then
    MSG="Connected. The remote has no branches yet. Use Make the remote match this folder."
    return 0
  fi
  CUR="$(G symbolic-ref --short -q HEAD 2>/dev/null)"
  if [ -z "$BR" ]; then
    if [ -z "$FRESH" ] && [ -n "$CUR" ] && have_remote "$CUR"; then
      BR="$CUR"
    else
      default_branch
      BR="$DB"
    fi
  fi
  [ -n "$BR" ] || fail "Cannot find a branch on the remote."
  have_remote "$BR" || fail "Branch not found on remote: $BR"
  if [ -n "$FRESH" ] || [ "$BR" != "$CUR" ] || [ "$OLDURL" != "$URL" ]; then
    G symbolic-ref HEAD "refs/heads/$BR" || fail "Cannot switch to branch $BR."
    run reset -q "origin/$BR" || fail "Reset failed. $ERR"
  fi
  run branch --set-upstream-to="origin/$BR" "$BR" || fail "Cannot set upstream. $ERR"
  MSG="Linked to $(printf '%s' "$URL" | sed -E 's#^[A-Za-z+.-]+://([^/@]*@)?##; s#\.git$##') ($BR)"
}

op_state() {
  MSG="Status refreshed"
  [ -d "$DEST" ] || fail "Folder not found: $DEST"
  if [ ! -e "$DEST/.git" ]; then
    MSG="Not a git repository"
  fi
}

op_fetch() {
  need_repo
  run fetch --prune origin || fail "Fetch failed. $ERR"
  MSG="Fetched"
}

op_pull() {
  need_repo
  run fetch --prune origin || fail "Fetch failed. $ERR"
  UP="$(upstream)"
  [ -n "$UP" ] || fail "Branch has no upstream. Push it first."
  BEHIND="$(G rev-list --count 'HEAD..@{u}' 2>/dev/null)"
  if [ "${BEHIND:-0}" -eq 0 ]; then
    MSG="Already up to date"
    return 0
  fi
  if [ -n "$(G status --porcelain=v1 -uno 2>/dev/null)" ]; then
    fail "Local changes block the update. Push or discard them first."
  fi
  if ! run rebase '@{u}'; then
    G rebase --abort >/dev/null 2>&1
    fail "Update conflicts with local commits. $ERR"
  fi
  MSG="Updated, $BEHIND new commit(s)"
}

op_autosync() {
  need_repo
  if ! run fetch --prune origin; then
    MSG="Could not check: $ERR"
    return 0
  fi
  UP="$(upstream)"
  if [ -z "$UP" ]; then
    MSG="Branch is not on the remote yet"
    return 0
  fi
  BEHIND="$(G rev-list --count 'HEAD..@{u}' 2>/dev/null)"
  AHEAD="$(G rev-list --count '@{u}..HEAD' 2>/dev/null)"
  if [ "${BEHIND:-0}" -eq 0 ]; then
    MSG="Up to date"
    return 0
  fi
  if [ "${AHEAD:-0}" -gt 0 ] || [ -n "$(G status --porcelain=v1 -uno 2>/dev/null)" ]; then
    MSG="Waiting: $BEHIND new commit(s) on the remote, but this folder has edits"
    return 0
  fi
  if ! run merge --ff-only '@{u}'; then
    MSG="Could not update: $ERR"
    return 0
  fi
  MSG="Auto-synced $BEHIND new commit(s)"
}

op_checkout() {
  need_repo
  B="$A1"
  [ -n "$B" ] || fail "Missing branch"
  if G show-ref --verify --quiet "refs/heads/$B"; then
    run checkout "$B" || fail "Checkout failed. $ERR"
  elif G show-ref --verify --quiet "refs/remotes/origin/$B"; then
    run checkout -b "$B" --track "origin/$B" || fail "Checkout failed. $ERR"
  else
    fail "Branch not found: $B"
  fi
  MSG="On branch $B"
}

op_push() {
  need_repo
  BR="$(G symbolic-ref --short -q HEAD 2>/dev/null)"
  if [ -z "$BR" ]; then
    run fetch --prune origin || fail "Fetch failed. $ERR"
    attach_branch
  fi
  CM="${A1:-Update from MPP Builder}"
  if [ -n "$(G status --porcelain=v1 -uall 2>/dev/null)" ]; then
    run add -A || fail "Stage failed. $ERR"
    run commit -m "$CM" || fail "Commit failed. $ERR"
  fi
  run fetch --prune origin || fail "Fetch failed. $ERR"
  if G rev-parse --verify --quiet "refs/remotes/origin/$BR" >/dev/null; then
    BEHIND="$(G rev-list --count "HEAD..origin/$BR" 2>/dev/null)"
    if [ "${BEHIND:-0}" -gt 0 ]; then
      if ! run rebase "origin/$BR"; then
        G rebase --abort >/dev/null 2>&1
        fail "Remote has new commits that conflict with yours. $ERR"
      fi
    fi
    AHEAD="$(G rev-list --count "origin/$BR..HEAD" 2>/dev/null)"
  else
    AHEAD="$(G rev-list --count HEAD 2>/dev/null)"
  fi
  if [ "${AHEAD:-0}" -eq 0 ]; then
    MSG="Nothing to push"
    return 0
  fi
  run push -u origin "$BR" || fail "Push failed. $ERR"
  MSG="Pushed $AHEAD commit(s) to $BR"
}

mfail() {
  unset GIT_INDEX_FILE
  [ -z "$IDX" ] || rm -f "$IDX"
  fail "$@"
}

mirror_base() {
  run fetch --prune origin || fail "Fetch failed. $ERR"
  attach_branch
  BASESHA=""
  if G rev-parse --verify --quiet "refs/remotes/origin/$BR" >/dev/null; then
    BASESHA="$(G rev-parse "refs/remotes/origin/$BR")"
  fi
  GD="$(G rev-parse --absolute-git-dir 2>/dev/null)"
  [ -n "$GD" ] || fail "Cannot find the git directory."
  IDX="$GD/mpp-mirror.index"
  rm -f "$IDX"
  export GIT_INDEX_FILE="$IDX"
  if [ -n "$BASESHA" ]; then
    run read-tree "$BASESHA" || mfail "Cannot read the remote files. $ERR"
  fi
  run add -A || mfail "Stage failed. $ERR"
  TREE="$(G write-tree 2>/dev/null)"
  unset GIT_INDEX_FILE
  rm -f "$IDX"
  [ -n "$TREE" ] || fail "Cannot read the files in this folder."
  BASETREE=""
  [ -z "$BASESHA" ] || BASETREE="$(G rev-parse "$BASESHA^{tree}" 2>/dev/null)"
}

op_mirrorplan() {
  need_repo
  mirror_base
  rm -f "$PLAN"
  {
    echo "BR|$BR"
    [ -n "$BASESHA" ] || echo "NEW|1"
    if [ -n "$BASESHA" ] && [ "$TREE" = "$BASETREE" ]; then echo "SAME|1"; fi
  } > "$PLAN.tmp"
  if [ -n "$BASESHA" ] && [ "$TREE" != "$BASETREE" ]; then
    G diff-tree -r --name-status --no-renames "$BASETREE" "$TREE" 2>/dev/null | awk -F '\t' 'NF>=2 { print $1 "|" $2 }' > "$PRAW"
    {
      echo "NA|$(grep -c '^A|' "$PRAW")"
      echo "NM|$(grep -c '^M|' "$PRAW")"
      echo "ND|$(grep -c '^D|' "$PRAW")"
      { grep '^D|' "$PRAW"; grep '^M|' "$PRAW"; grep '^A|' "$PRAW"; } | head -n 400
    } >> "$PLAN.tmp"
    rm -f "$PRAW"
  fi
  mv -f "$PLAN.tmp" "$PLAN"
  MSG="Compared"
}

op_mirror() {
  need_repo
  mirror_base
  CM="${A1:-Mirror folder from MPP Builder}"
  if [ -z "$BASESHA" ]; then
    if [ -n "$(G status --porcelain=v1 -uall 2>/dev/null)" ]; then
      run add -A || fail "Stage failed. $ERR"
      run commit -m "$CM" || fail "Commit failed. $ERR"
    fi
    run push -u origin "$BR" || fail "Push failed. $ERR"
    MSG="Created $BR on the remote"
    return 0
  fi
  if [ "$TREE" = "$BASETREE" ]; then
    OLDH="$(G rev-parse HEAD 2>/dev/null)"
    if [ "$OLDH" != "$BASESHA" ]; then
      G update-ref "refs/heads/$BR" "$BASESHA" || fail "Cannot move $BR."
      run reset -q || fail "Reset failed. $ERR"
    fi
    run branch --set-upstream-to="origin/$BR" "$BR" || true
    MSG="Already identical"
    return 0
  fi
  NEW="$(G commit-tree "$TREE" -p "$BASESHA" -m "$CM" 2>>"$LOG")"
  [ -n "$NEW" ] || fail "Cannot create the commit."
  run push origin "$NEW:refs/heads/$BR" || fail "Push failed. $ERR"
  G update-ref -m "mirror" "refs/heads/$BR" "$NEW" || fail "Cannot move $BR."
  run reset -q || fail "Reset failed. $ERR"
  run fetch --prune origin || true
  run branch --set-upstream-to="origin/$BR" "$BR" || true
  MSG="Remote now matches this folder"
}

op_discard() {
  need_repo
  run fetch --prune origin || fail "Fetch failed. $ERR"
  UP="$(upstream)"
  [ -n "$UP" ] || fail "Branch has no upstream."
  run reset --hard '@{u}' || fail "Reset failed. $ERR"
  run clean -fd || fail "Clean failed. $ERR"
  MSG="Reset to $UP"
}

if ! command -v git >/dev/null 2>&1; then
  NOGIT=1
  fail "git is missing. Run Install toolchain first."
fi

case "$OP" in
  clone) op_clone ;;
  link) op_link ;;
  state) op_state ;;
  fetch) op_fetch ;;
  pull) op_pull ;;
  autosync) op_autosync ;;
  checkout) op_checkout ;;
  push) op_push ;;
  discard) op_discard ;;
  mirrorplan) op_mirrorplan ;;
  mirror) op_mirror ;;
  *) fail "Unknown operation: $OP" ;;
esac

emit
echo "== $MSG"
printf 'SUCCESS|%s\n' "$MSG" > "$ST"
termux-wake-unlock 2>/dev/null
