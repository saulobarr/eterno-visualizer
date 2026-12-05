# Security Policy

## Supported versions

Eterno Studio is in early development. Only the latest build on the `main` branch (and the latest pre-release, if any) receives fixes.

## Reporting a vulnerability

**Please do not open a public issue for security problems.**

Use GitHub's private reporting instead: go to the **Security** tab of this repository → **Report a vulnerability**. If that button is not available, contact the maintainer through their GitHub profile and share the details only once a private channel is agreed.

Please include:
- what an attacker could do, and under what conditions;
- steps or a file that reproduces it (for example a crafted `.viz`, project JSON or media file);
- the device, Android version and app version.

This is a solo, unpaid project. I aim to acknowledge reports within 7 days and to agree on a disclosure date once a fix is ready. There is no bug bounty.

## Scope

In scope:
- Crashes or code execution from files the app opens: `.viz` archives, project and backup JSON, audio and image files.
- Path traversal or unsafe file writes when importing archives.
- Leaks of user data outside the app's own storage.
- Problems in the build or release pipeline (for example the signing setup in CI).

Out of scope:
- Issues that need a rooted device or physical access to an unlocked phone.
- Excessive CPU, heat or battery use from heavy exports (please report these as normal bugs).

## Design notes

- The app does not request the `INTERNET` permission and has no server component.
- `android:allowBackup` is disabled; only the launcher activity is exported.
- Release signing keys are never stored in the repository. CI reads them from encrypted secrets.
