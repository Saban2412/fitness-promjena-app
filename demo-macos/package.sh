#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
release="${1:?Numeric demo release required}"
arch="${2:?Architecture required}"
[[ "$release" =~ ^[0-9]+$ && "$(uname -s)" == Darwin && "$(uname -m)" == "$arch" ]]
# Build the H2 variant from a disposable copy of committed sources.
root="$PWD"
work=$(mktemp -d)
git archive HEAD | tar -x -C "$work"
cd "$work"
git apply demo-macos/h2.patch
bash mvnw "-Dmaven.repo.local=$work/m2" -B -ntp -pl desktop -am clean install -DskipITs
bash mvnw "-Dmaven.repo.local=$work/m2" -B -ntp -f demo-macos/pom.xml clean verify
mkdir -p "$root/demo-macos/target"
cp -R demo-macos/target/. "$root/demo-macos/target/"
cd "$root/demo-macos/target"
cp demo.jar input/
mkdir -p bundle export
name="Fitness Promjena Demo"
# Keep the working ARM build unchanged. Test the JavaFX software pipeline on Intel.
extra=(--java-options "-Dfp.demo.release=$release")
if [[ "$arch" == x86_64 ]]; then
  extra+=(--java-options "-Dprism.order=sw")
fi
jpackage --type app-image --input input --dest bundle --name "$name" \
  --main-jar demo.jar --main-class ba.fitnesspromjena.demo.DemoLauncher \
  --mac-package-identifier ba.fitnesspromjena.demo --app-version 0.3.0 \
  "${extra[@]}" --java-options "--enable-native-access=ALL-UNNAMED" \
  --add-modules java.se,jdk.unsupported,jdk.unsupported.desktop,jdk.localedata,jdk.zipfs
binary="bundle/$name.app/Contents/MacOS/$name"
test -x "$binary"
lipo "$binary" -verify_arch "$arch"
mkdir -p diagnostics
touch diagnostics/start
{
  uname -m
  sw_vers
  java -version
  file "$binary"
  ls input/javafx*.jar
} > diagnostics/environment.txt 2>&1
collect_failure() {
  status=$?
  trap - EXIT
  if [[ "$status" -ne 0 ]]; then
    set +e
    sleep 6
    cp smoke.log diagnostics/
    for report in "$HOME"/Library/Logs/DiagnosticReports/* /Library/Logs/DiagnosticReports/*; do
      [[ -f "$report" && "$report" -nt diagnostics/start ]] || continue
      case "${report##*/}" in
        Fitness*.ips|Fitness*.crash|java*.ips|java*.crash) cp "$report" diagnostics/ ;;
      esac
    done
    ls -lh diagnostics/
  fi
  exit "$status"
}
trap collect_failure EXIT
JAVA_TOOL_OPTIONS="-Dprism.verbose=true -XX:ErrorFile=$PWD/diagnostics/hs_err_pid%p.log" \
  "$binary" --smoke-test 2>&1 | tee smoke.log
grep -q FP_DEMO_LOGIN_OK smoke.log
trap - EXIT
cp ../Upute-za-trenera.txt bundle/
file="FitnessPromjena-Demo-0.3.0-$arch-$release.zip"
ditto -c -k --sequesterRsrc bundle "export/$file"
(cd export && shasum -a 256 "$file" > "$file.sha256")
