"""Publish the Windows build of a pushed JemRec commit with this PC's signing identity."""

import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import urllib.request
import zipfile


REPO = "MahramHussain/JemRec"
BRANCH = "feature/botim-support"
REF = f"refs/remotes/origin/{BRANCH}"
CERTIFICATE = "f07b3b6aa0ddda858992acf446995d7264d272754d34ebca012bceec43564857"
NAME = "JemRec-debug.apk"


def git(*args, **kwargs):
    return subprocess.check_output(["git", *args], text=True, **kwargs).strip()


def build(commit, folder):
    # The worktree may contain edits made since the push. Build only the pushed tree.
    archive = folder / "source.zip"
    git("archive", "--format=zip", f"--output={archive}", commit)
    with zipfile.ZipFile(archive) as source:
        source.extractall(folder)
    sdk = Path(os.environ.get("ANDROID_HOME") or Path.home() / "AppData/Local/Android/Sdk")
    java = os.environ.get("JEMREC_JAVA_HOME") or os.environ.get("JAVA_HOME")
    if not java or 'JAVA_VERSION="21.' not in (Path(java) / "release").read_text():
        java = next((Path.home() / ".jdks").glob("temurin-21*"), None)
    if not java:
        raise RuntimeError("Set JEMREC_JAVA_HOME to JDK 21")
    env = {k: v for k, v in os.environ.items() if not k.startswith("GIT_")}
    env.update(JAVA_HOME=str(java), ANDROID_HOME=str(sdk))
    subprocess.run([folder / "gradlew.bat", "--quiet", ":app:assembleDebug",
                    "--dependency-verification", "strict"], cwd=folder, env=env, check=True)
    apk = folder / "app/build/outputs/apk/debug/app-debug.apk"
    tools = sdk / "build-tools/36.0.0"
    report = subprocess.check_output([tools / "apksigner.bat", "verify", "--print-certs", apk],
                                     env=env, text=True)
    if re.findall(r"Signer #\d+ certificate SHA-256 digest: (\w+)", report) != [CERTIFICATE]:
        raise RuntimeError("Unexpected APK signer. Check the local Android debug keystore.")
    info = json.loads(apk.with_name("output-metadata.json").read_bytes())
    if info["applicationId"] != "com.jemcik.jemrec" or info["variantName"] != "debug":
        raise RuntimeError("Unexpected APK package or variant")
    return apk.read_bytes(), info["elements"][0]["versionName"]


def publish(commit, apk, version):
    # Reuse Git Credential Manager. No credentials in the repo, command line or Gradle.
    data = git("credential", "fill", input=f"protocol=https\nhost=github.com\npath={REPO}.git\n\n",
               env=dict(os.environ, GIT_TERMINAL_PROMPT="0", GCM_INTERACTIVE="Never"))
    token = dict(line.split("=", 1) for line in data.splitlines())["password"]

    def request(path, method="GET", body=None):
        upload = isinstance(body, bytes)
        host = "uploads" if upload else "api"
        headers = {"Authorization": f"Bearer {token}", "Accept": "application/vnd.github+json",
                   "Content-Type": "application/vnd.android.package-archive" if upload else "application/json"}
        if body is not None and not upload:
            body = json.dumps(body).encode()
        req = urllib.request.Request(f"https://{host}.github.com/repos/{REPO}/{path}",
                                     data=body, headers=headers, method=method)
        with urllib.request.urlopen(req, timeout=300) as response:
            return json.load(response)

    tag = f"apk-{commit}"
    digest = "sha256:" + hashlib.sha256(apk).hexdigest()
    notes = (f"Custom Android debug build for the BOTIM and GoChat fork. Download **{NAME}** below.\n\n"
             f"Source commit: {commit}\n\nAPK {digest}\n\nSigning certificate SHA-256: {CERTIFICATE}")
    release = next((r for r in request("releases?per_page=100") if r["tag_name"] == tag), None)
    if release is None:
        release = request("releases", "POST", {
            "tag_name": tag, "target_commitish": commit, "draft": True, "body": notes,
            "name": f"JemRec {version} · BOTIM + GoChat · {commit[:8]}",
        })
    if not release["draft"]:
        print("Already published:", release["html_url"])
        return
    if release["target_commitish"] != commit:
        raise RuntimeError("Existing draft targets another commit")
    path = f'releases/{release["id"]}'
    asset = next((a for a in release["assets"] if a["name"] == NAME), None)
    if asset is None:
        asset = request(f"{path}/assets?name={NAME}", "POST", apk)
    if asset["state"] != "uploaded" or asset["size"] != len(apk) or asset["digest"] != digest:
        raise RuntimeError("Draft APK differs from the local build. Inspect the release before retrying.")
    if request(f"git/ref/heads/{BRANCH}")["object"]["sha"] != commit:
        raise RuntimeError("Branch moved. Leaving the older build as a draft.")
    published = request(path, "PATCH", {"draft": False, "body": notes, "make_latest": "true"})
    if published["draft"] or published["tag_name"] != tag:
        raise RuntimeError("GitHub did not publish the expected release")
    print("Published:", published["html_url"])
    print(f"Download: https://github.com/{REPO}/releases/latest/download/{NAME}")


def main():
    if git("remote", "get-url", "--push", "origin") != f"https://github.com/{REPO}.git":
        raise RuntimeError("Unexpected push remote")
    commit = git("rev-parse", "--verify", REF)
    if sys.argv[1:] not in (["--retry"], ["--check"], [commit]):
        sys.exit("Use --check to build and verify locally or --retry to publish the last push.")
    print(f"Building JemRec for {commit} ...", flush=True)
    with tempfile.TemporaryDirectory(prefix="jemrec-") as tmp:
        apk, version = build(commit, Path(tmp))
    print("Verified APK SHA-256:", hashlib.sha256(apk).hexdigest(), flush=True)
    if sys.argv[1:] != ["--check"]:
        publish(commit, apk, version)


if __name__ == "__main__":
    main()
