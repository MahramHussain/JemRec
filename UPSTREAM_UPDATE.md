# Maintaining the JemRec BOTIM and GoChat build

## Download the current APK

[Download JemRec-debug.apk](https://github.com/MahramHussain/JemRec/releases/latest/download/JemRec-debug.apk)
or [browse previous builds](https://github.com/MahramHussain/JemRec/releases).
These are debug builds of the fork. For an in-place update, use the same
signing certificate as your current installation (section 5).

On the signing PC a local Git hook runs after a successful push of
`feature/botim-support` to `origin`. It builds that exact commit in a temporary
directory, checks the certificate, uploads a draft, checks the GitHub asset
digest and publishes the release under `apk-<commit>`. The key stays on the
PC. Keep these tags separate from the original project's numeric tags.

The hook uses Python 3, JDK 21, the Android SDK, Git Credential Manager
and the standard HTTPS origin. For a new clone on the signing PC, review
the scripts first. If the clone has no reference-transaction hook or custom
hooks path, install it from the project root with
`Copy-Item tools/apk-reference-transaction .git/hooks/reference-transaction`.
Run `python -I tools/publish_apk.py --check` for a local verification.
If publishing fails, the Git push still stands. Inspect any draft and run
`python -I tools/publish_apk.py --retry` for the current remote-tracking tip.

The separate [Fork APK workflow](https://github.com/MahramHussain/JemRec/actions/workflows/fork-apk.yml)
also provides a test artifact for branch pushes from other machines. Its
temporary signing key changes between runners. Use Releases for updates.

## Upstream baseline for the next update

The latest integrated [official release is 1.25](https://github.com/jemcik/JemRec/releases/tag/1.25)
at `8ce20d1d7c04451be26a1f1ccbf8a363d88d7d63`. The fork uses `origin`
for MahramHussain/JemRec and `upstream` for jemcik/JemRec. Skip the one-time
setup below on this clone. Check the next tag descends from this baseline.

- Keep the manifest queries and `VoipApps` entries for `net.gochat.app`
  (`gochat`) and `im.thebot.messenger` (`botim`). Both use the upstream
  daemon and settings export. Preserve both tags when reading old filenames.
- Keep GoChat notification handling separate from BOTIM notification IDs.
  Retest `GoChatCaller`, `VoipCallNotes` and the per-recording caller editor.
  The switches for recording and notification access remain opt-in.
- Preserve `FileNames.defaultFormat` and the stored `file_names` key.
  An absent choice uses **With the caller**. Explicit formats still win.
- Keep fork text in matching `strings_fork.xml` files for each language.
  Run `tools/Test-JemRecUpdate.ps1` after merging and inspect the Settings
  and player screenshots when upstream changes their layout.
- When updating AndroidX Core, check `AndroidFilePaths` against FileProvider.
  The Robolectric shadow passes Android separators to the original root
  check on Windows. Remove it when FileProvider handles host separators.
  `AppStorageTargetTest` covers both valid and out-of-root paths.
- On a supported phone, test incoming and outgoing GoChat voice and video
  calls, back-to-back calls with different people, and a rejected call.
  Check both voices, hang-up, app label, name, direction and playback after
  reopening. Repeat with caller names off and with GoChat off. Automated
  tests use simulated notifications and audio packets.

## Keeping edited caller names across reinstalls

Update in place and let the recording list load before uninstalling. JemRec
copies existing BOTIM and GoChat edits into writable recordings. The edited
name travels with the file when shared. After reinstalling, grant access to
the same recordings so JemRec can read the names back.

For a recording from an older installation, save the name again and approve
Android’s request to modify that recording if prompted. A local-only warning
means the file could not store the edit. Bookmark backups contain no names.

## Changes in the 1.18.4 fork

Update the installed fork in place before uninstalling. With the recording
list loaded, choose **Settings → Saving → Bookmark backup → Create backup**.
Save the file in Documents or another location that survives uninstall.
JemRec updates it on individual and bulk bookmark changes. It contains
SHA-256 hashes of recording filenames and their keep or remove decisions.
It contains no audio. Keep the recordings separately with their original
filenames. A missing bookmark from a previous install needs to be marked
again if neither the file nor a backup remembers it.

After a reinstall, grant access to the recordings and choose **Bookmark
backup → Restore** before enabling auto-delete. Select the same backup
file to grant access again. Its saved decisions override embedded marks
for matching names, including marks removed from read-only files. The
selected file becomes the active backup. If an update fails, create a new
backup while the current installation still has the marks.

The player expands and folds in Memo, Deck and Multitrack. Each tap on
playback speed steps through 1×, 1.5×, 1.75×, 2×, then back to 1×.
Its setting applies to playback only. When updating upstream, check that
speed survives a route change, a seek and a pause, and that the waveform
and media session follow playback. Check backup creation, bulk changes and
restore with a test recording from an older installation.

## Historical starting point

Inspected on 2026-12-04. The checked-out branch is `feature/botim-support`.
It, local `main`, and `origin/main` all point to `8510981`. The official
`1.13.5` tag points to `1e1420e`, one commit earlier. A read-only query to
the official remote confirmed both the tag and the main commit. `origin`
currently points to `https://github.com/jemcik/JemRec.git` for fetch and push.
There is no separate `upstream` remote. The custom changes are in the working
tree and need an approved checkpoint before an update.

| Change group | Files |
| --- | --- |
| Windows build and verification | `.gitattributes`, `app/build.gradle.kts`, `shellserver/build.sh`, `gradle/verification-metadata.xml`, `docs/DEVELOPMENT.md` |
| BOTIM registration | `app/src/main/AndroidManifest.xml`, `app/src/main/java/com/jemcik/jemrec/calls/VoipApps.kt` |
| BOTIM test expectations | `app/src/test/java/com/jemcik/jemrec/calls/VoipTest.kt`, `app/src/test/screenshots/messenger-calls-before-14.png`, `app/src/test/screenshots/messenger-calls-none-installed.png` |
| Maintenance procedure | `UPSTREAM_UPDATE.md` |

BOTIM has one package query and one registry entry. The registry supplies its
label, settings switch, and stable `botim` filename tag. Keep that tag for
historical recordings. The capture daemon, protocol, and recording permissions
are shared with the existing apps. This is a small merge surface. Upstream
changes to the registry or manifest can usually retain both additions.
Screenshot references and dependency verification metadata are more likely to
need manual reconciliation. A change to Android audio behavior still needs
device testing even when Git merges the code cleanly.

The current debug APK recorded both sides of a BOTIM voice call on a Samsung
SM-S938B running Android 17. Detection logged a start and an end. The 43
focused JVM and Settings checks passed. BOTIM video-call audio and alternate
audio routes were deferred by the owner. Record those as untested until there
is device evidence.

## 1. Set up the repository once

Keep local `main` available as an upstream reference and keep
`feature/botim-support` as the maintained custom line. Use a fork under your
account as `origin` and use `upstream` to read the official repository.
Preserve upstream attribution, the license, and notices in the fork.

After explicit approval, create the fork on GitHub and run these commands in
the current clone. Replace `YOUR_GITHUB_ACCOUNT` with the fork owner.

```powershell
git remote rename origin upstream
git remote add origin https://github.com/YOUR_GITHUB_ACCOUNT/JemRec.git
git remote -v
git branch -vv
```

The inherited `release` workflow can write tags and publish releases in the
official repository. Keep its repository guard on the `decide` job when
integrating upstream changes. Also disable that workflow in the fork's
Actions settings before enabling other workflows because the fork's initial
`main` still has the upstream workflow definition. Keep the signing key out of
GitHub Actions. GitHub documents [fork remote configuration](https://docs.github.com/en/pull-requests/how-tos/work-with-forks/configuring-a-remote-repository-for-a-fork).

Review the uncommitted work before staging. After explicit approval, commit
each group separately using explicit paths. Recheck the staged diff before
each commit.

```powershell
git status --short --branch
git diff --check

git add -- .gitattributes app/build.gradle.kts shellserver/build.sh gradle/verification-metadata.xml docs/DEVELOPMENT.md
git diff --cached --check
git diff --cached --stat
git commit -m "Support the pinned JemRec toolchain on Windows"

git add -- app/src/main/AndroidManifest.xml app/src/main/java/com/jemcik/jemrec/calls/VoipApps.kt
git diff --cached --check
git diff --cached --stat
git commit -m "Register BOTIM for JemRec VoIP audio recording"

git add -- app/src/test/java/com/jemcik/jemrec/calls/VoipTest.kt app/src/test/screenshots/messenger-calls-before-14.png app/src/test/screenshots/messenger-calls-none-installed.png UPSTREAM_UPDATE.md
git diff --cached --check
git diff --cached --stat
git commit -m "Update BOTIM regression expectations and document upstream updates"

git add -- .github/workflows/custom-update.yml .github/workflows/release.yml tools/Test-JemRecUpdate.ps1
git diff --cached --check
git diff --cached --stat
git commit -m "Add read-only verification for custom JemRec updates"
```

A push is a separate approval. When approved, push the custom branch
explicitly with `git push -u origin feature/botim-support`. Keep upstream
release tags local to this clone. Avoid broad tag pushes and force pushes.

## 2. Select and verify an official release tag

Start with a clean, checkpointed custom branch and a known-good APK saved
outside the build directory. Review the [official release notes](https://github.com/jemcik/JemRec/releases).
Use the exact published tag, including a leading `v` if present. Run each
command in order and stop on an unexpected error.

```powershell
git status --short --branch
$Tag = Read-Host 'Exact official release tag'
if ($Tag -notmatch '^v?[0-9]+(\.[0-9]+){1,2}$') { throw 'Review the release tag format' }
$UpstreamRef = "refs/tags/upstream/JemRec/${Tag}"
git ls-remote --exit-code upstream "refs/tags/${Tag}" "refs/tags/${Tag}^{}"
git fetch --no-tags upstream "refs/tags/${Tag}:${UpstreamRef}"
git cat-file -t $UpstreamRef
git rev-parse "${UpstreamRef}^{commit}"
git show --no-patch --format=fuller "${UpstreamRef}^{commit}"
git show "${UpstreamRef}:gradle.properties"
git log --oneline --left-right "feature/botim-support...${UpstreamRef}"
```

Compare the fetched object ID and peeled commit with the official tag and
release page. For a signed annotated tag, run `git verify-tag $UpstreamRef`
with a trusted upstream signing key. An unsigned or lightweight tag requires
checking the official source and commit ID. The local 1.13.5 tag is
lightweight. Stop and investigate a changed tag, an unexpected commit, or a
failed signature on a signed tag. Use `git merge-base --is-ancestor
<previous-official-commit> $UpstreamRef` to check release ancestry before
integrating. For the first update, the previous official commit is `1e1420e`.

## 3. Merge only in an integration worktree

After explicit approval for the merge, start the integration worktree from the
current custom branch. Use an unused directory and branch name. These
commands assume the regular clone is `C:\project\JemRec`.

```powershell
$IntegrationBranch = "codex/update/$Tag"
$IntegrationPath = "C:\project\JemRec-update-$Tag"
$KnownGood = (git rev-parse feature/botim-support).Trim()
git worktree add -b $IntegrationBranch $IntegrationPath $KnownGood
Set-Location -LiteralPath $IntegrationPath
git merge --no-ff --no-commit $UpstreamRef
git status --short
git diff --name-only --diff-filter=U
```

Review the upstream changes even when the merge reports no conflicts.
For each conflict, inspect the base, local, and incoming versions before editing.
For example, while the manifest is unmerged:

```powershell
git diff --cc -- app/src/main/AndroidManifest.xml
git show :1:app/src/main/AndroidManifest.xml
git show :2:app/src/main/AndroidManifest.xml
git show :3:app/src/main/AndroidManifest.xml
```

- **BOTIM.** Keep the manifest query for `im.thebot.messenger` and the
  registry entry with the `botim` tag. If upstream adds BOTIM, reconcile
  its implementation with this one and preserve readback of existing tags
  with a compatibility test if needed.
- **Windows.** Carry forward Git Bash discovery, AGP SDK discovery and
  environment propagation, LF checkout, Windows D8 invocation, argument-file
  paths, and checksum portability. Apply new upstream toolchain pins
  consistently across Gradle, the daemon script, and CI. Review rather than
  discard changes to the Unix path.
- **Verification.** Keep the wrapper checksum and strict dependency
  verification. Reconcile metadata per artifact. Check newly needed
  checksums against the official publisher or another trusted source. A
  changed Gradle version may need its own verified source ZIP entry if IDE
  sync resolves it.
- **Settings references.** Regenerate changed golden PNGs from the resolved
  code and inspect their differences. Binary PNGs have no useful text merge.
  For the two current references the exact command is in the next section.

Stage each resolved file individually with `git add -- <path>`. Confirm
`git diff --name-only --diff-filter=U` returns nothing, then review
`git diff --cached --check`, `git diff --cached --stat`, and the affected
source. After approval for the merge commit, run
`git commit -m "Merge upstream JemRec $Tag"` in this worktree. Build and
test that exact commit before promoting it. If tests require a fix, keep
those fixes in separately reviewed commits and rebuild the new tip.

## 4. Build and test the candidate

Use the updated release's documented pins. The current Windows baseline is
Temurin 21, Gradle wrapper 9.9.3, Git for Windows, Android platforms 36 and
37.1, and Build Tools 36.0.0. Set `ANDROID_HOME` for both the build and the
daemon analysis task. An alternate Git for Windows location can be set with
`JEMREC_BASH`. Keep per-machine settings outside tracked source.

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\temurin-21.0.13.1"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat --version
.\gradlew.bat :app:buildShellServer assembleDebug --dependency-verification strict --console=plain
pwsh -NoProfile -File ./tools/Test-JemRecUpdate.ps1
git diff --check
```

Check the exit status of each command. Verify the packaged daemon using
these commands from the same worktree:

```powershell
Add-Type -AssemblyName System.IO.Compression.FileSystem
$Jar = (Resolve-Path 'shellserver/jemrec-capture.jar').Path
$DebugApk = (Resolve-Path 'app/build/outputs/apk/debug/app-debug.apk').Path
$JarArchive = [IO.Compression.ZipFile]::OpenRead($Jar)
try {
    if (-not $JarArchive.GetEntry('classes.dex')) { throw 'Capture JAR lacks classes.dex' }
} finally { $JarArchive.Dispose() }

$ApkArchive = [IO.Compression.ZipFile]::OpenRead($DebugApk)
try {
    $Entry = $ApkArchive.GetEntry('assets/jemrec-capture.jar')
    if (-not $Entry) { throw 'APK lacks the capture JAR' }
    $Stream = $Entry.Open()
    try {
        if ((Get-FileHash -InputStream $Stream).Hash -ne (Get-FileHash -LiteralPath $Jar).Hash) {
            throw 'Packaged JAR differs from the built JAR'
        }
    } finally { $Stream.Dispose() }
} finally { $ApkArchive.Dispose() }
Get-FileHash -Algorithm SHA256 -LiteralPath $Jar
```

Compare daemon hashes across two clean builds using the same toolchain if
build logic or pins changed. Run the Linux build and tests through CI when
available, and check Android Studio sync when the wrapper or IDE source
checksums change.

To regenerate the two Settings references after an intentional app-list
change, run the capture command once, inspect both PNG diffs, then rerun the
same command with `-PrecordScreens=true` removed to verify them normally.

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*.ui.screens.SettingsScreenshots.messengerCallsBeforeAndroid14' --tests '*.ui.screens.SettingsScreenshots.messengerCallsNoneInstalled' -PrecordScreens=true --dependency-verification strict
```

### Device regression checklist

Use a consenting participant and log **pass**, **fail**, **blocked**, or
**untested** per case. Record device model, Android version, app version,
direction, audio route, and a short result. Leave recordings and contact
details on the device.

- [ ] Install a candidate manually on an approved test device after automated
  checks pass. Confirm upgrade, launch, recorder readiness, existing settings,
  older recording playback, and existing pairing.
- [ ] BOTIM incoming and outgoing voice calls. Confirm start, hang-up, save,
  each participant's speech, playback after reopening, and correct BOTIM label.
- [ ] BOTIM incoming and outgoing video calls. Verify both sides of the
  audio. The APK produces audio recordings for video calls.
- [ ] BOTIM reject or cancel, disconnect, and two calls back to back. Check
  for false recordings, truncated saves, or calls combined into one file.
- [ ] BOTIM earpiece, speakerphone, Bluetooth, and wired audio where
  available. Check live audibility as well as playback. Use the earpiece to
  distinguish copied remote speech from speakerphone bleed.
- [ ] BOTIM background and locked-screen cases. Verify a file is finalized
  when the call ends.
- [ ] BOTIM caller names when enabled and present in the call notification.
  Verify the generic BOTIM label when a name is unavailable. Check that BOTIM
  appears only when installed and that the per-app switch controls recording.
- [ ] Existing WhatsApp voice and video, Telegram, imo, and Google Meet
  call or meeting tests where available. Confirm two-sided audio on supported
  routes. For any other installed supported app, confirm its setting remains
  available and run a call or meeting smoke test. Mark unavailable apps
  explicitly.
- [ ] Cellular incoming and outgoing calls. Check both voices and verify
  that disabling BOTIM leaves other configured recording behavior intact.
- [ ] Saving to the default or chosen folder, playback, and existing
  recording metadata. Verify Ask first on at least one enabled app.

Save the exact APK hash, commit, official tag, signing certificate, version
code, and test results in a private release record. An accepted untested case
should remain labeled untested.

## 5. Keep APK upgrades on the same signing identity

The installed custom line uses package `com.jemcik.jemrec` and the current
local Android debug key. The prototype is version code `11305` and has
public signing certificate SHA-256
`f07b3b6aa0ddda858992acf446995d7264d272754d34ebca012bceec43564857`.
Gradle's debug signing report and the prototype APK agree. The existing store
is `%USERPROFILE%\.android\debug.keystore` on the build PC, alias
`AndroidDebugKey`. Freeze and securely back up that exact store outside the
repository, then verify the public fingerprint after any restore. Keep the key
and its credentials in separate protected storage and out of CI, chat, build
logs, and command arguments. Use the existing verified key for this private
installation series. A new random debug keystore or the official JemRec APK
will have a different signing identity. [Android signing and updates](https://developer.android.com/studio/publish/app-signing)

Keep one private ledger of allocated version codes across devices. Use a
candidate code at least as high as the official source code and higher than
every code already installed or allocated in this custom line. The existing
build accepts a local Gradle property override, so the upstream version
formula and tag metadata can stay intact. For a retry that replaces the
same test artifact, record the exact code and hash in the test notes.

```powershell
$Code = [int](Read-Host 'Next approved custom version code')
$Name = Read-Host 'Version label, e.g. 1.13.6-botim.1'
.\gradlew.bat :app:assembleDebug "-PjemrecVersionCode=$Code" "-PjemrecVersionName=$Name" --dependency-verification strict
if ($LASTEXITCODE -ne 0) { throw 'Candidate build failed' }

$Tools = Join-Path $env:ANDROID_HOME 'build-tools/36.0.0'
$Apk = (Resolve-Path 'app/build/outputs/apk/debug/app-debug.apk').Path
$ExpectedCertificate = 'f07b3b6aa0ddda858992acf446995d7264d272754d34ebca012bceec43564857'
$SigningReport = & "$Tools/apksigner.bat" verify --verbose --print-certs $Apk
if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed' }
$Certificates = @($SigningReport | Select-String '^Signer #\d+ certificate SHA-256 digest:')
if ($Certificates.Count -ne 1 -or $Certificates[0].Line -notmatch "$ExpectedCertificate$") {
    throw 'APK signer differs from the custom signing identity'
}
$Badging = & "$Tools/aapt2.exe" dump badging $Apk
if ($LASTEXITCODE -ne 0 -or -not ($Badging -match "^package: name='com\.jemcik\.jemrec' versionCode='$Code'")) {
    throw 'APK package or version code differs from the approved candidate'
}
$VerifiedApkHash = (Get-FileHash -Algorithm SHA256 -LiteralPath $Apk).Hash
$VerifiedApkHash
```

Update `$Tools` if the accepted upstream release changes the pin. Require
the expected public certificate, package ID, and version code before any
install. Preserve the built APK outside `app/build` before building another.
For a future private non-debug build, review a separate switch to
`assembleRelease` and the existing environment-backed release signing
configuration. Reuse the verified signing identity if the current
installation must upgrade in place, and test that exact release variant.
Introducing a different key requires a separately tested signing-lineage
migration or a fresh installation. [APK signature verification](https://developer.android.com/tools/apksigner)

## 6. Promote or roll back

After the automated and agreed device checks pass, get explicit approval to
promote the integration branch. Confirm the main worktree still points at the
expected custom tip and is clean before fast-forwarding it.

```powershell
Set-Location -LiteralPath 'C:\project\JemRec'
git status --short --branch
git switch feature/botim-support
git merge --ff-only $IntegrationBranch
git rev-parse HEAD
```

Compare the resulting commit with the tested commit. An approved install
uses the exact already-tested artifact. Compare the installed version and
signing identity with the private release record. Set `$Apk` and
`$VerifiedApkHash` to the archived candidate path and recorded hash if you
are in a new session. Install on the intended phone with:

```powershell
$Adb = Join-Path $env:ANDROID_HOME 'platform-tools/adb.exe'
& $Adb devices
$DeviceSerial = Read-Host 'Authorized target serial from adb devices'
if ((Get-FileHash -Algorithm SHA256 -LiteralPath $Apk).Hash -ne $VerifiedApkHash) {
    throw 'APK differs from the tested artifact'
}
& $Adb -s $DeviceSerial install -r $Apk
if ($LASTEXITCODE -ne 0) { throw 'In-place install failed' }
```

Launch the app and confirm recorder readiness and existing recordings after
the update. Push to the fork and publish an APK only under separate explicit
approval. Never publish or install a candidate automatically.

- **Uncommitted merge fails.** In the integration worktree run
  `git merge --abort` and check `git status --short --branch`. The custom
  branch still points to the previous checkpoint. A committed candidate that
  fails checks can be left on its integration branch for diagnosis, with no
  promotion.
- **A promoted source update needs reversal.** With approval, work on a
  clean recovery branch based on the promoted tip. Verify the merge commit
  and its first parent, then use `git revert -m 1 <merge-commit>` if that
  merge is the change to reverse. Review and revert any dependent follow-up
  commits separately. Test and promote the recovery commit through the same
  process. A later Git merge will remember the original merge ancestry, so
  review how to reapply the reverted changes before retrying that release.
- **A newer APK is already installed.** Preserve recordings first. Build
  the previous known-good commit in a separate worktree with the same
  package and signing key, and allocate a new higher version code:

```powershell
Set-Location -LiteralPath 'C:\project\JemRec'
$RecoveryPath = 'C:\project\JemRec-recovery'
$KnownGood = Read-Host 'Previously tested custom commit'
git worktree add --detach $RecoveryPath $KnownGood
Set-Location -LiteralPath $RecoveryPath
$RecoveryCode = [int](Read-Host 'Recovery version code greater than installed')
.\gradlew.bat :app:assembleDebug "-PjemrecVersionCode=$RecoveryCode" --dependency-verification strict
```

  Verify and test the recovery APK against data upgraded by the newer code
  on a test device before using it on the main phone. A higher version code
  allows Android to accept the package update with the same signer. Older
  code can still fail to read data migrated by newer code. If that happens,
  prefer a forward fix or an explicitly approved restore from backup.

## 7. Run the verification workflow

After resolving the candidate worktree and setting the toolchain from
section 4, run the shared verification script from that worktree:

```powershell
pwsh -NoProfile -File ./tools/Test-JemRecUpdate.ps1
```

The script runs the debug build with strict dependency verification on
both operating systems. Windows runs the focused VoIP, manifest, filename,
and Settings checks. The full upstream suite has existing Windows test
failures, including storage tests and a shell proof check. Linux runs the
full JVM suite, daemon Error Prone checks, and lint. Both check the packaged
daemon and print SHA-256 values for the daemon and APK. Git changes, custom
APK signing, and device testing are separate steps. Use section 5 to verify
the locally built installable APK's signer.

`JemRec custom update checks` runs that same script on Windows and Linux
for pull requests targeting `feature/botim-support`. It can also run on
demand from the fork's Actions tab. Set the custom branch as the fork's
default branch so that the manual workflow is discoverable. Verify the
release workflow is disabled before enabling or dispatching the custom
one. This workflow uses read-only repository permissions and no custom
signing secrets, and publishes no releases or APKs.
