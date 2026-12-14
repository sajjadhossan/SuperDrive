---
name: superdrive-workflow
description: Mandatory working contract for the SuperDrive Android project. Use for every task in this repository - implementation, bug fixing, verification, version bumps, git pushes and APK releases. Enforces production-only code (no demos), a mandatory bug hunt before finishing, minimal diffs, and the push-until-release loop.
---

# SuperDrive Workflow

The contract for all work on SuperDrive. Follow it in order.

## 0. Non-negotiables

- No demo, mock, placeholder or fake data in shipped code or UI. If found, delete it and implement the real behavior.
- Do only what was asked. No extra features, files, dependencies, refactors or formatting changes.
- Never touch unrelated or already-working code; never break something that works.
- Minimal diff: exactly the lines the task needs.
- Real, current information only - read the files, run the commands. Never invent results.
- Speed matters, but only for verifiably correct work.

## 1. Before starting

1. Read `AGENTS.md`, the design doc, and the current state: `git status`, `git log --oneline -5`.
2. Check for uncommitted or unrelated changes; leave them alone.
3. Route the task to the matching installed skills (skill-router, android-native-dev, kotlin-patterns, gravitas, ...) and follow them.
4. If the task is ambiguous and a wrong guess would be costly, ask one precise question. Otherwise decide, state the decision, and proceed.

## 2. While working

- Smallest change consistent with the design and existing architecture.
- No dead code, no unused imports, no leftover debug logs, no hardcoded secrets.
- Add a dependency only when it is really needed.
- If a bug is found on the way, fix it only if it is inside the task's scope; otherwise report it.

## 3. Bug hunt and verification (mandatory before every commit)

1. Re-read the full diff (`git diff`) line by line; remove accidental changes.
2. Build: `./gradlew assembleDebug` (and `assembleRelease` when the release config exists) must pass.
3. Tests: `./gradlew testDebugUnitTest` must pass. Every bug fix gets a regression test when feasible.
4. Grep the diff for junk: `TODO`, `FIXME`, `demo`, `sample`, `placeholder`, `println`, secrets.
5. Check the edge cases of the changed code (empty, null, error path, permission denied, retry).
6. If something cannot be run here (no device/emulator), write the exact manual test steps in the commit message and report it honestly.
7. Verification failed -> fix and repeat. Never commit a failing state.

## 4. Git, versioning and APK release

For every unit of work:

1. Bump the version in `app/build.gradle.kts` in the same commit:
   - `versionCode` = previous + 1 (strictly increasing, never reused)
   - `versionName` = semver (`MAJOR.MINOR.PATCH`)
2. One logical change per commit, Conventional Commits style (`feat:`, `fix:`, `chore:` ...).
3. Commit and push to the GitHub repo (`main` unless told otherwise):
   `git push origin main`
4. Watch the CI run: `gh run list --limit 3`, `gh run watch`.
5. If the run fails: read the logs (`gh run view <id> --log-failed`), fix the cause, verify locally, bump the version again, commit and push again.
6. Repeat until a GitHub Release (tag `v<versionName>`) with the signed APK asset exists: `gh release view v<versionName>`.
7. Never stop while a push has not produced a released APK.

If no GitHub remote exists yet, create the repo (`gh repo create SuperDrive --private --source=. --remote=origin --push`) unless told otherwise.

CI requirements (`.github/workflows/release.yml`, added when the Android project exists):
- Trigger: push to `main`.
- Steps: checkout -> JDK setup -> `./gradlew assembleRelease` -> create GitHub Release `v<versionName>` with the APK attached.
- Signing secrets from the repository secrets; the keystore is never committed.

## 5. APK update compatibility

- One permanent signing key for the app's lifetime. Keystore and passwords stay out of git (CI secrets / local `keystore.properties`).
- Never change `applicationId` or the signing key after the first release.
- Same signature + higher `versionCode` => the new APK installs as an update over the old one; no uninstall needed.
- APK asset name: `SuperDrive-<versionName>.apk`.

## 6. Reporting

After each task, report briefly:

- what changed and why
- files touched
- verification evidence (commands + results)
- version, commit hash, release link
- remaining risk or manual test steps

Report honestly; a failed or unverified step is reported as such.
