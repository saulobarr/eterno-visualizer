# Contributing to Eterno Studio

Thanks for taking the time. Eterno Studio is maintained by one person in their spare time, so replies can take a few days. Small, focused contributions are the easiest to review.

## The most useful things you can do

1. **Test on your phone and report what happens.** The app has mostly been tested on a single device. A report that says "on a Pixel 7 / Android 14 the 4K export fails at 30%" is extremely valuable.
2. **Report bugs** with the bug template: steps, device, Android version, app version and, if possible, a screen recording.
3. **Suggest features** with the feature template. Describe the video you are trying to make, not only the control you want.
4. **Send code** for an issue that is already discussed.

## Before you write code

- Open or comment on an issue first, so we agree on the approach before you spend time on it.
- One pull request = one topic. Avoid mixing refactors with features.
- No large reformatting or file moves without discussion.

## Development setup

- JDK 17, Android SDK API 36.
- Build and run the tests:

  ```bash
  ./gradlew :app:testDebugUnitTest :app:assembleDebug
  ```

- If you touched a shader (GLSL inside a Kotlin string):

  ```bash
  python3 tools/shaders/check_shaders.py app/src/main/java
  ```

## Rules the codebase depends on

- **Preview = export.** Anything that animates must be a function of *media time*, never of the wall clock, `System.nanoTime()` or frame counters. The same code draws the preview and the MP4.
- **No per-frame allocation** in render loops (preview and export).
- **Seamless loops** (Ambient Studio): periodic motion must complete a whole number of cycles per loop.
- **Old projects must still open.** New JSON fields need defaults; schema changes need a migration test.
- **GLSL ES 3.0 for mobile drivers.** Use explicit precision and no desktop-only features. CI compiles every shader.
- **Tests:** add or update JVM unit tests for logic you change. CI refuses a build without executed tests.

## Third-party code and assets

- Only contribute code or assets you wrote yourself, or that are under a licence compatible with this project (MIT, Apache-2.0, BSD, OFL for fonts, CC0/CC-BY for art). Name the source and licence in the pull request and in `THIRD_PARTY_NOTICES.md`.
- **Do not contribute code decompiled or extracted from other apps**, or assets without a clear licence. Such pull requests will be closed.
- Never commit keystores, passwords, API keys or `.env` files.

## Commit and pull request style

- Code, identifiers and commit messages in English. Discussion can be in English or Portuguese.
- Describe what changes for the user, how you tested it, and on which device.
- CI must be green before review.

## Licensing of contributions

The project licence has not been chosen yet. Until a `LICENSE` file is added, please open an issue before contributing code, so the terms are clear for everyone. Once it exists, contributions are accepted under that licence.
