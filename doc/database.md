# The database

Everything is saved in Cloud Firestore. The app has no server of its own, so the security rules do the job of one: they check every change and refuse the ones that aren't allowed.

- The rules are in [`firebase/firestore.rules`](../firebase/firestore.rules), and their tests in [`firebase/tests`](../firebase/tests).
- The Kotlin classes for each document, and the paths to them, are in the app's [`data`](../app/src/main/java/io/github/itsayyy/eventlottery/data) folder.

If you change a field, change it in both places. `RulesMatchTest` fails when they don't match.

## What is saved where

| Path | What it is | Who can read it |
|---|---|---|
| `users/{person}` | A profile | That person, admins |
| `users/{person}/alerts/{alert}` | Something an organizer told them | That person, admins |
| `contacts/{contact}/people/{person}` | Lets an organizer find someone to invite | Anyone who types the exact name, email or phone |
| `events/{event}` | An event | Everyone signed in, unless it's invite-only or removed |
| `events/{event}/entries/{person}` | One person's place in the draw | That person, the organizers, admins |
| `events/{event}/invites/{person}` | An invite to the waiting list, or to be a co-organizer | That person, the organizers, admins |
| `events/{event}/codes/{secret}` | The QR code of a private event, for ten minutes | Anyone who knows the secret, until it runs out |
| `events/{event}/comments/{comment}` | A comment | Everyone who can see the event |
| `handovers/{event}` | The owner is asking co-organizers to take over the event | The owner, and whoever is asked right now. Once nobody is asked anymore, all its organizers |
| `posters/{event}` | The poster and how it sits on the card | Everyone who can see the event |
| `alertLog/{line}` | One line for every message sent | Admins, and whoever sent it |
| `moves/{person}` | That this person agreed to move their things to an account. It's deleted afterwards | That person |
| `admins/{person}` | An empty document. Having one makes someone an admin | That person, admins |

`{person}` is always the ID that the phone signed in with.

## Events

| Field | Meaning |
|---|---|
| `name`, `description`, `place` | What people read. The description can be empty |
| `startsAt`, `endsAt`, `repeatsWeekly` | When it is. `endsAt` can be null |
| `priceCents` | 1500 is $15. Zero is free |
| `ownerId`, `ownerName` | Who created it, or took it over. The name follows their profile. If they deleted their profile while others are asked to take over, their ID stays here but not in `organizerIds` |
| `organizerIds` | Everyone who can run it: the owner first, then co-organizers, 10 at most |
| `inviteOnly` | A private event. It isn't listed, and people can only join with an invite, from an organizer or its QR code |
| `verifiedOnly` | Only people with a verified account can join. It starts off. Everyone can still see the event, and people who joined before it was turned on stay in |
| `registrationOpensAt`, `registrationClosesAt` | When people can join |
| `spots` | How many people get in. It's the number in the card's corner |
| `waitingListLimit` | How many people can join, or null for no limit |
| `needsLocation` | Whether joining asks for a location |
| `answerDays` | How long someone has to answer after being picked. It can't change after the first draw |
| `waitingCount` | People in the draw right now |
| `takenSpots` | People who were picked or accepted. Never more than `spots` |
| `drawnAt` | When names were last drawn, or null. A replacement draw changes it too |
| `drawnFrom`, `drawnNames` | How many names were in the latest draw, and how many of them were picked. The result says so, like "14 of 52". The other counts can't, because they change when people answer or leave |
| `hasPoster` | Whether `posters/{event}` exists |
| `removed` | Taken down. Events are never deleted, so the people who joined can still see what happened |
| `createdAt` | When it was created |

## Verified accounts

Everyone starts with the phone's own account, which has no email. An account counts as verified once its email is confirmed, or if it's a Google account. The rules read this from what Firebase says about the person asking, so the app can't claim it. It's only checked when someone joins, invited or not.

A phone learns that an email was confirmed the next time the app comes to the front. Until then the rules still refuse.

Firebase Authentication keeps the accounts and passwords. Nothing about them is saved in the database.

## Logging in to an account someone already had

A phone can join draws and create events before anyone logs in, and all of that is saved under the phone's own ID. When someone logs in to an older account, it moves to the account's ID.

First both have to agree. The phone, while it still has its own ID, saves `moves/{phone}` with the account's ID in `to`. The account saves `moves/{account}` with the phone's ID in `from`. Each can only write its own, so nobody can take someone else's things. Both have `agreedAt`, and the phone's yes counts for an hour. Only a phone without an account can agree to give its things away. An email that was never confirmed doesn't count as one, because nobody can log in with it yet.

After that the account may do the following, and the rules refuse anything else:

| What | How it moves |
|---|---|
| An entry | The same entry under the account's ID, with the account's name and email. `selectedAt` stays, so a spot keeps its deadline, and `seenDrawAt` stays, so a result doesn't turn face down again |
| Both are in one draw | One entry stays. The phone's only wins when it's `ENROLLED` and the account's isn't. The count that had the other one goes down by 1, so a spot that's given up can be drawn again |
| An event | The account takes the phone's place in `organizerIds`, and in `ownerId` and `ownerName` if the phone was the owner. If the account is in that draw, its entry is deleted and the count goes down |
| The phone is in the draw of an event that the account organizes | The entry is deleted and the count goes down |
| A place on the list to take over an event | The account takes the phone's place in `people`, with the time it had left |
| An invite, an alert | The same document under the account's ID |
| A comment | `authorId` and `authorName` change, and nothing else |

Lines in `alertLog` keep the ID that sent them. If the account never had a profile, it gets the phone's.

`AccountMove` does all of this while the phone still has its own ID, one event at a time. If the connection drops halfway, logging in again moves the rest.

## A private event's QR code

A public event's code has the event's ID in it and works forever. A private event's code is an invite, so it has a random secret instead, and it's a new one every time an organizer shows it.

1. The organizer's phone makes up a secret of 20 letters and digits and saves `codes/{secret}` under the event. Only organizers can, and only the server sets `createdAt`. The code says `eventlottery://invite/{event}/{secret}`.
2. Whoever scans it saves their own invite, with the secret in `code`. The rules look the secret up and refuse it ten minutes after `createdAt`, so the time on either phone doesn't matter.
3. From then on it's an invite like any other. They can join for as long as joining is open, and the dates, the limit and verified accounts still count.

A newer code doesn't stop an older one, so two organizers can show one each. A code stops early when whoever made it is no longer an organizer, or when the event becomes public or is removed. Someone who hasn't filled in their profile gets an invite with an empty `name`.

Nobody can list codes, change them or delete them. Old ones stay in the database, but they're tiny and do nothing.
## Handing over an event

The owner can ask up to 3 co-organizers to take over, one after another. That's one document in `handovers`, with the event's ID.

| Field | Meaning |
|---|---|
| `people` | Who to ask, in order |
| `answerHours` | How long each of them has, from 1 hour up. All of it together has to fit before the event starts |
| `turn` | The first place in `people` that hasn't said no. It starts at 0 |
| `turnStartedAt` | When that person was asked |
| `askText`, `refusedText` | What the alerts say: to whoever is asked, and when everyone said no |
| `logId` | The line in `alertLog`. The alert to whoever is asked has the same ID, so nobody gets two |

There's no server that could ask the next person when time runs out. So nobody saves whose turn it is: `turnAt` in the app and `whoseTurn` in the rules both work it out from the times above. The first person in the list who still has time left is asked. Each one's time ends `answerHours` after the one before them, and someone who isn't a co-organizer anymore is skipped.

- **Saying no** moves `turn` past them and restarts the clock, so the next one gets their whole time.
- **Saying yes** makes them the owner and deletes the handover. The old owner becomes a co-organizer, with an accepted invite like the others have.
- **Everyone said no:** the event stays with its owner, who gets an alert. If the owner has deleted their profile, the event comes down, and everyone who joined gets an alert.
- **The event starts:** the asking stops, whatever the times say, and the event goes ahead. It goes by `startsAt` as it is now, so moving the date counts. For a weekly event it's the next time it takes place, so one that has been running for a while can still be handed over.

The alerts for a turn that starts because time ran out are written by the phone they're for, the next time it looks. `HandoverCheck` does that, and it also takes the event down when it has to.

## Entries

| Status | Meaning | Can become |
|---|---|---|
| `WAITING` | In the draw. People who weren't picked stay here, because there could be another round | `SELECTED` |
| `SELECTED` | Picked, and hasn't answered | `ENROLLED`, `CANCELLED` |
| `ENROLLED` | Accepted | `SELECTED` (taking it back in time), `CANCELLED` |
| `CANCELLED` | Was picked but isn't going. `cancelledBy` says whether they declined (`ENTRANT`), the organizer cancelled them (`ORGANIZER`), or time ran out (`NO_ANSWER`) | `SELECTED` (taking back a decline in time, if the spot is still free) |

Leaving the draw deletes the entry. There is no "left" status.

The time to answer ends `answerDays` days after `selectedAt`. `answerDeadline` works that out. Nothing happens by itself when it passes: the rules stop accepting an answer, and the organizer's app marks the entry `NO_ANSWER` when they draw a replacement.

An entry keeps a copy of the person's name and email, so organizers can see their list without reading profiles. When a profile changes, its entries are updated too.

### Turning over the result

`seenDrawAt` says which draw's result someone has turned over, by the time of that draw. There's a result waiting when it isn't the same as:

- `selectedAt`, for someone who was picked
- the event's `drawnAt`, for someone who wasn't

After a replacement draw, that's true again for everyone who was in it. It has to be, because if only the person who was picked had a new card, seeing one would give the result away.

It's the draw's time and not the moment they turned the card, because names can be drawn again while someone is looking at an old result. Then the rules refuse it, and the new result stays face down.

## What has to be saved together

The rules look at all the changes in one batch or transaction. These belong together, and the rules refuse half of them.

| To do this | Save these together |
|---|---|
| Join | The new entry, and `waitingCount` + 1. Use a transaction, so two people can't take the last place |
| Join by invite | The same, and the invite set to `ACCEPTED` |
| Leave | Delete the entry, and `waitingCount` − 1 |
| Draw names | Each entry set to `SELECTED` with `selectedAt`, and the event's `waitingCount`, `takenSpots`, `drawnAt`, `drawnFrom` and `drawnNames`. Use a transaction |
| Turn over a result | Only `seenDrawAt`, with `selectedAt` or the event's `drawnAt` |
| Decline | The entry set to `CANCELLED`, and `takenSpots` − 1 |
| Take back a decline | The entry set to `SELECTED`, and `takenSpots` + 1 |
| Cancel someone | The entry set to `CANCELLED`, and `takenSpots` − 1 |
| Make someone a co-organizer | Add them at the end of `organizerIds`, one person at a time. Delete their entry if they have one, and lower the count |
| Accept being a co-organizer | Add yourself to `organizerIds`, and set the invite to `ACCEPTED`. If you're in the draw, delete your entry and lower the count |
| Take back a no to an invite | Nothing else. `status` goes back to `PENDING` and `answeredAt` to null |
| Move an entry to an account | The account's entry, and deleting the phone's. When only one of two can stay, also the count that had the other |
| Move an event to an account | `organizerIds`, with `ownerId` and `ownerName` for an owner. If the account is in the draw, delete its entry and lower the count |
| Start a handover | The `alertLog` line, the handover, and the alert for the first person |
| Say no to a handover | `turn` and `turnStartedAt`, and the alert for the next person. After the last one, the alert for the owner |
| Take over an event | `ownerId`, `ownerName` and `organizerIds` with the new owner first, deleting the handover, and an accepted invite for the old owner |
| Take an event down | `removed`, and one line in `alertLog`. Then an alert for everyone who joined |
| Add or remove a poster | The poster, and `hasPoster` |
| Send a message | One line in `alertLog` first, then an alert for each person with that line's ID in `logId` |
| Save a profile | The profile, and its `contacts`. Delete the contacts that no longer apply. After a new name or email, also `name` and `email` in the person's entries, and `ownerName` in the events they own |
| Stop being a co-organizer | Take yourself out of `organizerIds` |
| Delete a profile | One event at a time: the entry and that event's count. Before that, the owner chose for each event that isn't over: take it down, or hand it over and leave. Then their invites, comments and alerts. The contacts and the profile go last, so it can be tried again if the connection drops. `PersonRemover` does all of it |

Every "at" field that records when something happened has to be `FieldValue.serverTimestamp()`. The rules compare it with the server's clock, so a phone with the wrong time can't cheat. Saving a new `Event`, `Comment`, `Poster` or `InviteCode` does this by itself: leave its time as null.

What stays after someone deletes their profile: the events they created, and the lines in `alertLog` for messages they sent. Both still have their name. When an admin removes someone, all the events they own come down.

## Limits to know about

- **Alerts: 15 people in one batch.** Rules may only look up 20 documents for each batch, and every alert needs a lookup. Save the log line by itself, then the alerts in batches with the same `logId`. If someone in a batch has just left the draw, the rules refuse all of it, so `MessageRepository` sends those one at a time.
- **Drawing has no such limit.** A thousand names at once is tested.
- **Two people changing one event at once.** The rules check a change against the newest version of the event, so the slower phone can get `PERMISSION_DENIED` when it did nothing wrong. Firestore only tries again by itself for `ABORTED`. For counts that anyone can change, use `FieldValue.increment`, and run the transaction again after a refusal. The second time shows the real reason. `EntryRepository.save` does this.
- **Following something you're not allowed to see.** `snapshots()` then ends with a `CancellationException`, and the `FirebaseFirestoreException` with the real reason is among its causes. `Live.kt` in `finding` handles this.
- **The rules can't count.** They stop an event from being overfilled by its own numbers, but they trust the organizer's app to change `takenSpots` by the number of people it picked.
- **There's no server that sends anything.** Alerts are saved right away, but a phone only shows one once it looks. `AlertCheckWorker` does that about every 15 minutes while the app is closed, with three small reads each time, and one more for each spot that's waiting for an answer. The free plan has 50,000 reads a day, which is about 170 phones checking around the clock.
- **Poster pictures** are saved in the document itself, up to 700 KB. If they move to Firebase's file storage, only the `image` field changes.

## Search indexes

Searches that combine fields need an index, listed in [`firebase/firestore.indexes.json`](../firebase/firestore.indexes.json). The emulator doesn't ask for them but the real database does, so add one there with any new search.

## Run it on your computer

You need Node 22 and Java 21.

```
cd firebase
npm install
npm test            # tests the rules
npm run emulators   # starts a pretend Firebase that the debug app connects to
```

The emulators' own page, at http://localhost:4000, shows what's saved. To make yourself an admin there, add an empty document to `admins` whose ID is your user ID.
