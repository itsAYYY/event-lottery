# Where things go

The code is in [`app/src/main/java/io/github/itsayyy/eventlottery`](../app/src/main/java/io/github/itsayyy/eventlottery). It's split by what people do in the app, so a feature's screen, logic and data are next to each other.

| Folder | What's in it |
|---|---|
| `finding` | The events list, search, the event page, joining and leaving, the QR scanner, my events, how the lottery works |
| `organizing` | Creating and editing events, their QR codes, posters and comments |
| `draw` | The draw, the result, accepting and declining, the lists of people, the map |
| `alerts` | Alerts, invites, and messages from organizers |
| `profile` | Someone's own details, and signing in |
| `admin` | What admins look through and take down |

These are shared by all of them:

| Folder | What's in it |
|---|---|
| `theme` | Colours, corners, fonts and text sizes. Use `Lottery.colors`, `Lottery.shapes` and `MaterialTheme.typography`, never a colour, corner or size of your own. Material's own buttons and sheets need the shape passed in, as in `Button(shape = Lottery.shapes.button)` |
| `card` | The playing card. `EventCard` draws the front of every kind, and `CardBack` the back |
| `navigation` | The list of every screen, and the floating bar |
| `parts` | What the screens are made of: `Page` and `ListPage` are the frame with the blue top, `NothingHere` and `NotHereYet` are for empty, loading, broken and offline, `AskSheet` asks a question, and `LocalBottomMessages` shows a message at the bottom, with Undo if it needs one. There are also rows for people, events and links, tabs with numbers, and a `Chip` for filters |
| `data` | The documents in the database and the paths to them. [`database.md`](database.md) explains them. `eventLink` and `eventIdIn` are what a QR code says and how to read it, and `inviteLink` and `inviteIn` do the same for private events |

## Building a screen

1. Find it in `navigation/Routes.kt`. Every planned screen is already there.
2. In its folder's `Screens.kt` file, replace the `Placeholder` with the real screen.
3. Open other screens with `navController.navigate(EventPage(eventId))`. This works even when the other screen is still a placeholder.
4. Put it in a `Page` or `ListPage`. They keep it clear of the floating bar, the keyboard and the phone's own bars.
5. Take pictures of it on every `Phone` in the tests, and call `assertTextFits` to find words that are cut off.

A screen gets its state from a ViewModel, and the ViewModel gets its data from a repository in the same folder. Only repositories use `Database`.

Everything the whole app shares comes from `AppDependencies`. A ViewModel gets it like this:

```kotlin
val Factory = viewModelFactory {
    initializer {
        val app = this[APPLICATION_KEY] as EventLotteryApp
        AlertsViewModel(AlertRepository(app.dependencies.database, app.dependencies.account))
    }
}
```

`account.userId` is who is using the phone. It arrives as soon as the phone is signed in, so a repository can wait for it. It changes when someone logs in or out, so collect it with `flatMapLatest`:

```kotlin
val mine = account.userId.flatMapLatest { userId -> database.entriesOf(userId).snapshots() }
```

`account.state` says more: when signing in failed and why, whether there's an account, and with `isVerified`, whether this person can join events for verified accounts.

Changes to a shared folder go in a pull request of their own, so other work can pick them up first.

## Tests

| Kind | Where | Run it with |
|---|---|---|
| Logic and screens | `app/src/test`, in the same folders | `./gradlew testDebugUnitTest` |
| Repositories, against the real rules | `app/src/test`, using `PretendFirebase` | `npm run test:app` in `firebase` |
| Database rules | `firebase/tests` | `npm test` in `firebase` |

`PretendFirebase` gives a test as many signed-in phones as it needs, and puts documents in place with the rules off. `npm run test:app` starts the emulators and runs everything in `app/src/test`. Without the emulators, the tests that need them are skipped.

To take a screenshot in a test, call `saveScreenshot("name")`. GitHub adds it to the `screenshots` branch, in a folder for the pull request.
