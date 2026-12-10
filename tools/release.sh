#!/usr/bin/env bash
# Build a signed release APK locally and prepare a GitHub Releases draft. No secrets live here.
set -euo pipefail

fail() {
  printf 'release: %s\n' "$*" >&2
  exit 1
}

usage() {
  printf '%s\n' \
    'Usage: tools/release.sh <version> [--publish]' \
    '' \
    'Build and verify a signed APK, write its SHA-256 and draft release notes.' \
    'Without --publish nothing is sent to GitHub. --self-check tests naming and checksums.'
}

VERSION=""
PUBLISH=false
SELF_CHECK=false
for arg in "$@"; do
  case "$arg" in
    --publish) PUBLISH=true ;;
    --self-check) SELF_CHECK=true ;;
    -h | --help)
      usage
      exit 0
      ;;
    -* ) fail "unknown flag: $arg" ;;
    *)
      [[ -z "$VERSION" ]] || fail "only one version is allowed"
      VERSION="$arg"
      ;;
  esac
done

sha256_file() {
  if command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$1" | awk '{print $1}'
  elif command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$1" | awk '{print $1}'
  else
    fail "neither shasum nor sha256sum is available"
  fi
}

artifact_name() {
  printf 'wod-coach-%s.apk' "$1"
}

write_checksum() {
  local file="$1" name="$2"
  printf '%s  %s\n' "$(sha256_file "$file")" "$name" >"$file.sha256"
}

verify_checksum() {
  local file="$1" name="$2"
  [[ "$(basename "$file")" == "$name" ]] || return 1
  [[ "$(head -n 1 "$file.sha256")" == "$(sha256_file "$file")  $name" ]]
}

self_check() {
  mkdir -p build
  local tmp expected actual payload
  tmp="$(mktemp -d build/release-self-check.XXXXXX)"
  expected="$(artifact_name 0.1.0)"
  [[ "$expected" == "wod-coach-0.1.0.apk" ]] || fail "unexpected artifact name: $expected"
  payload="$tmp/$expected"
  printf 'synthetic payload\n' >"$payload"
  write_checksum "$payload" "$expected"
  actual="$(head -n 1 "$payload.sha256")"
  [[ "$actual" == "$(sha256_file "$payload")  $expected" ]] ||
    fail "unexpected checksum content: $actual"
  verify_checksum "$payload" "$expected" || fail "checksum rejected the matching file"
  printf 'tampered\n' >>"$payload"
  if verify_checksum "$payload" "$expected"; then
    fail "checksum accepted a modified file"
  fi
  rm -rf "$tmp"
  printf 'self-check passed: artifact name and SHA-256 file\n'
}

if [[ "$SELF_CHECK" == true ]]; then
  self_check
  exit 0
fi

[[ -n "$VERSION" ]] || {
  usage >&2
  exit 1
}
[[ "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || fail "version must look like 0.1.0"

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

[[ "$(git rev-parse --abbrev-ref HEAD)" == "main" ]] || fail "releases are built from main"
[[ -z "$(git status --porcelain)" ]] || fail "the working tree must be clean"

gradle_version="$(sed -n 's/^VERSION_NAME=//p' gradle.properties | head -n 1)"
[[ "$gradle_version" == "$VERSION" ]] ||
  fail "gradle.properties has VERSION_NAME=$gradle_version, not $VERSION"

for variable in WODCOACH_KEYSTORE WODCOACH_KEYSTORE_PASSWORD WODCOACH_KEY_ALIAS WODCOACH_KEY_PASSWORD; do
  [[ -n "${!variable:-}" ]] || fail "$variable is required for a signed release"
done
[[ -f "$WODCOACH_KEYSTORE" ]] || fail "keystore not found: $WODCOACH_KEYSTORE"

./gradlew :app:assembleRelease

apk_source="$(find app/build/outputs/apk/release -maxdepth 1 -type f -name '*.apk' -print -quit)"
[[ -n "$apk_source" ]] || fail "assembleRelease produced no APK"

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[[ -n "$sdk" ]] || fail "ANDROID_HOME or ANDROID_SDK_ROOT must point to the Android SDK"
[[ -d "$sdk/build-tools" ]] || fail "no build-tools found under $sdk"
apksigner="$(find "$sdk/build-tools" -maxdepth 2 -name apksigner -print | sort | tail -n 1)"
[[ -n "$apksigner" && -x "$apksigner" ]] || fail "apksigner not found under $sdk/build-tools"
"$apksigner" verify --print-certs "$apk_source"

output_dir="$ROOT/dist"
mkdir -p "$output_dir"
name="$(artifact_name "$VERSION")"
apk="$output_dir/$name"
cp "$apk_source" "$apk"
write_checksum "$apk" "$name"

previous_tag="$(git tag --merged HEAD --sort=-version:refname | grep -v "^v${VERSION}$" | head -n 1 || true)"
if [[ -n "$previous_tag" ]]; then
  range="$previous_tag..HEAD"
else
  range="HEAD"
fi
commits="$(git log --no-merges --pretty=format:'- %s' "$range")"
notes="$output_dir/wod-coach-${VERSION}.notes.md"
changelog=""
if [[ -f CHANGELOG.md ]]; then
  changelog="$(
    awk -v version="$VERSION" '
      /^## / {
        if (inside) exit
        inside = ($0 ~ "^## \\[" version "\\]")
        next
      }
      inside { buffer = buffer $0 "\n" }
      END {
        sub(/^\n+/, "", buffer)
        sub(/\n+$/, "", buffer)
        printf "%s", buffer
      }
    ' CHANGELOG.md
  )"
fi
if [[ -n "$changelog" ]]; then
  printf '# %s\n\n%s\n' "$VERSION" "$changelog" >"$notes"
else
  printf '# %s\n\n%s\n' "$VERSION" "$commits" >"$notes"
fi

printf 'APK: %s\n' "$apk"
printf 'Checksum: %s\n' "$apk.sha256"
printf 'Release notes: %s\n' "$notes"

if [[ "$PUBLISH" == true ]]; then
  command -v gh >/dev/null 2>&1 || fail "gh is required to publish"
  gh release create "v$VERSION" --draft --title "v$VERSION" --notes-file "$notes" \
    "$apk" "$apk.sha256"
  printf 'Draft release v%s created.\n' "$VERSION"
else
  printf 'Dry run: nothing published. Add --publish to create the draft release.\n'
fi
