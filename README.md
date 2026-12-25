# Event Lottery

An Android app for popular events with limited spots. People join a waiting list while registration is open, then the organizer draws names at random, so getting in doesn't depend on being the fastest to tap.

This is my rebuild of a team project from CMPUT 301 at the University of Alberta. The original is [CMPUT301W26glitch1/glitch1-alpha](https://github.com/CMPUT301W26glitch1/glitch1-alpha), and its full history is kept in this repository. Our last team commit is `0ba5f10`. Everything after it is the rebuild.

## Run it

1. Open this folder in Android Studio.
2. Pick an emulator with Android 8.0 or newer.
3. Press Run.

From a terminal, `./gradlew assembleDebug` builds the app and `./gradlew testDebugUnitTest` runs the tests. Both need JDK 21. GitHub runs them on every pull request.

## Look around

[Where things go](doc/folders.md) explains the folders, and [the database](doc/database.md) explains what is saved and who may change it.

## Built with

Kotlin and Jetpack Compose. Library versions are in [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

## The original team

[aarib44](https://github.com/aarib44), [emontoya113](https://github.com/emontoya113), [itsAYYY](https://github.com/itsAYYY), [rislam2-stack](https://github.com/rislam2-stack), [Vadish19](https://github.com/Vadish19) and [jchellak](https://github.com/jchellak). Our original mockups and diagrams are in [`doc`](doc).

## Fonts

Titles are in [Tall Soft](licenses/TallSoft.txt), which is Anton with its corners rounded. Everything else is in [Hanken Grotesk](licenses/HankenGrotesk.txt). Both are under the SIL Open Font License.
