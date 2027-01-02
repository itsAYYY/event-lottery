# Event Lottery

An Android app for popular events with limited spots. People join a waiting list while registration is open, then the organizer draws names at random, so getting in doesn't depend on being the fastest to tap.

This is my rebuild of a team project from CMPUT 301 at the University of Alberta. The original is [CMPUT301W26glitch1/glitch1-alpha](https://github.com/CMPUT301W26glitch1/glitch1-alpha), and its full history is kept in this repository. Our last team commit is `0ba5f10`. Everything after it is the rebuild.

## Run it

1. Open this folder in Android Studio.
2. Start the pretend Firebase, so the app has something to talk to: `npm install` and then `npm run emulators`, both in the `firebase` folder. This needs Node 22 and Java 21.
3. Pick an emulator with Android 8.0 or newer, and press Run.

To use a real Firebase project instead:

1. Under Authentication, turn on Anonymous, Email/Password and Google.
2. Create a Firestore database, then publish the rules and indexes from the `firebase` folder.
3. In the project settings, add an Android app named `io.github.itsayyy.eventlottery` with your computer's SHA-1 fingerprint. Google sign-in needs that.
4. Put the project's `google-services.json` in `app`. Git ignores that file.

To see the map of where people joined, get a key for the Maps SDK for Android and add it to `local.properties` as `MAPS_API_KEY=...`. Git ignores that file too. Without a key, only that map won't load.

From a terminal, `./gradlew assembleDebug` builds the app and `./gradlew testDebugUnitTest` runs the tests. Both need JDK 21. GitHub runs them on every pull request.

## Look around

[Where things go](doc/folders.md) explains the folders, and [the database](doc/database.md) explains what is saved and who may change it.

## Built with

Kotlin and Jetpack Compose. Library versions are in [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

## The original team

[aarib44](https://github.com/aarib44), [emontoya113](https://github.com/emontoya113), [itsAYYY](https://github.com/itsAYYY), [rislam2-stack](https://github.com/rislam2-stack), [Vadish19](https://github.com/Vadish19) and [jchellak](https://github.com/jchellak). Our original mockups and diagrams are in [`doc`](doc).

## Fonts

Titles are in [Tall Soft](licenses/TallSoft.txt), which is Anton with its corners rounded. Everything else is in [Hanken Grotesk](licenses/HankenGrotesk.txt). Both are under the SIL Open Font License.
