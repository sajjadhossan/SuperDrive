# SuperDrive - Agent Working Contract

Project: SuperDrive - a Telegram-backed Android drive app.
Design: `docs/superpowers/specs/2026-12-14-superdrive-design.md`
Full workflow skill: `.opencode/skills/superdrive-workflow/SKILL.md` (load it for any development task).

## Hard rules (every task)

- **Production only.** No demos, mocks, placeholders, sample data or "coming soon" in shipped code. If demo content is found, remove it and implement the real behavior.
- **Exactly the task.** No extra features, files, dependencies, refactors or formatting. Never touch unrelated or already-working code.
- **Minimal diff.** Change only what the task requires.
- **Never break what works.** If working code must change, prove it still works afterwards.
- **Verify, don't claim.** Build passes, tests pass, artifact exists. Evidence over assertions; never invent results.
- **Hunt bugs before finishing.** Re-read the diff, run the checks, test edge cases. A task is not done while a known bug remains.
- **Real information only.** Read the actual files and run the actual commands; never guess.

## Skill routing

Before a task, classify it and route to the matching installed skills (e.g. `skill-router`, `android-native-dev`, `kotlin-patterns`, `gravitas`), then follow them.

## Git and release loop

Every unit of work ends with: version bump -> commit -> push -> CI builds the APK -> GitHub Release.

- Keep pushing until the APK release succeeds; on failure fix the cause, bump the version and push again.
- Same signing key + strictly increasing `versionCode` so a new APK updates over the old install without uninstalling.
