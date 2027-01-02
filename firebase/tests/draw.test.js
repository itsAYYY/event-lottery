import { describe, it } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { collection, doc, getDocs, increment, serverTimestamp, updateDoc, writeBatch } from 'firebase/firestore';
import { DAY, closedEvent, entry, fromNow, openEvent, profile, startDatabase } from './setup.js';

const database = startDatabase('draw');
const swim = 'events/swim';
const entryOf = uid => `${swim}/entries/${uid}`;

const waiting = {
  [entryOf('ana')]: entry('ana', 'Ana'),
  [entryOf('ben')]: entry('ben', 'Ben'),
  [entryOf('cara')]: entry('cara', 'Cara'),
};
const picked = (changes = {}) => entry('ana', 'Ana', { status: 'SELECTED', selectedAt: fromNow(-DAY), ...changes });
const drawnEvent = (changes = {}) => closedEvent({ takenSpots: 1, drawnAt: fromNow(-DAY), ...changes });

/** Draws the way the app does: everyone picked and the event's counts are saved together. */
const draw = (uid, winners, changes = { drawnAt: serverTimestamp() }, names = 3) => {
  const phone = database.as(uid);
  const batch = writeBatch(phone);
  winners.forEach(winner => batch.update(doc(phone, entryOf(winner)), { status: 'SELECTED', selectedAt: serverTimestamp() }));
  batch.update(doc(phone, swim), {
    waitingCount: increment(-winners.length),
    takenSpots: increment(winners.length),
    drawnFrom: names,
    drawnNames: winners.length,
    ...changes,
  });
  return batch.commit();
};

const answer = (uid, changes, spots = 0) => {
  const phone = database.as(uid);
  const batch = writeBatch(phone).update(doc(phone, entryOf(uid)), changes);
  if (spots) batch.update(doc(phone, swim), { takenSpots: increment(spots) });
  return batch.commit();
};
const accepted = { status: 'ENROLLED', answeredAt: serverTimestamp() };
const declined = { status: 'CANCELLED', answeredAt: serverTimestamp(), cancelledBy: 'ENTRANT' };
const undone = { status: 'SELECTED', answeredAt: null };

describe('drawing names', () => {
  it('works for an organizer once registration has closed', async () => {
    await database.given({ [swim]: closedEvent({ waitingCount: 3 }), ...waiting });
    await assertSucceeds(draw('olga', ['ana', 'ben']));
  });

  it('works for a co-organizer', async () => {
    await database.given({ [swim]: closedEvent({ waitingCount: 3, organizerIds: ['olga', 'omar'] }), ...waiting });
    await assertSucceeds(draw('omar', ['ana']));
  });

  it('is refused while people can still join', async () => {
    await database.given({ [swim]: openEvent({ waitingCount: 3 }), ...waiting });
    await assertFails(draw('olga', ['ana']));
  });

  it('is refused for anyone else', async () => {
    await database.given({ [swim]: closedEvent({ waitingCount: 3 }), ...waiting });
    await assertFails(draw('ana', ['ana']));
  });

  it('can’t pick more people than there are spots', async () => {
    await database.given({ [swim]: closedEvent({ waitingCount: 3 }), ...waiting });
    await assertFails(draw('olga', ['ana', 'ben', 'cara']));
  });

  it('can’t overfill the event with a second draw', async () => {
    await database.given({ [swim]: drawnEvent({ waitingCount: 3, takenSpots: 2 }), ...waiting });
    await assertFails(draw('olga', ['ana']));
  });

  it('can draw a replacement for someone who gave up their spot', async () => {
    await database.given({ [swim]: drawnEvent({ waitingCount: 3 }), ...waiting });
    await assertSucceeds(draw('olga', ['ana']));
  });

  it('can’t pick someone who gave up their spot or already has one', async () => {
    await database.given({ [swim]: drawnEvent({ takenSpots: 0 }), [entryOf('ana')]: picked({ status: 'CANCELLED', cancelledBy: 'ENTRANT' }) });
    await assertFails(draw('olga', ['ana']));
    await database.given({ [entryOf('ana')]: picked({ status: 'ENROLLED', answeredAt: fromNow(-1_000) }) });
    await assertFails(draw('olga', ['ana']));
  });

  it('has to record that a draw happened, and when each person was picked', async () => {
    await database.given({ [swim]: closedEvent({ waitingCount: 3 }), ...waiting });
    await assertFails(draw('olga', ['ana'], {}));
    await assertFails(draw('olga', ['ana'], { drawnAt: fromNow(-DAY) }));
    const phone = database.as('olga');
    await assertFails(writeBatch(phone)
      .update(doc(phone, entryOf('ana')), { status: 'SELECTED', selectedAt: fromNow(5 * DAY) })
      .update(doc(phone, swim), { waitingCount: 2, takenSpots: 1, drawnAt: serverTimestamp(), drawnFrom: 3, drawnNames: 1 })
      .commit());
  });

  it('records the time again for a replacement', async () => {
    await database.given({ [swim]: drawnEvent({ waitingCount: 3 }), ...waiting });
    await assertFails(draw('olga', ['ana'], {}));
    await assertFails(draw('olga', ['ana'], { drawnAt: fromNow(-DAY / 2) }));
    await assertSucceeds(draw('olga', ['ana']));
  });

  it('can’t change anything else about the person who was picked', async () => {
    await database.given({ [swim]: closedEvent({ waitingCount: 3 }), ...waiting });
    const pick = changes => {
      const phone = database.as('olga');
      return writeBatch(phone)
        .update(doc(phone, entryOf('ana')), { status: 'SELECTED', selectedAt: serverTimestamp(), ...changes })
        .update(doc(phone, swim), { waitingCount: 2, takenSpots: 1, drawnAt: serverTimestamp(), drawnFrom: 3, drawnNames: 1 })
        .commit();
    };
    await assertFails(pick({ name: 'Friend' }));
    await assertFails(pick({ seenDrawAt: serverTimestamp() }));
    await assertSucceeds(pick({}));
  });

  it('is refused once the event was removed', async () => {
    await database.given({ [swim]: closedEvent({ waitingCount: 3, removed: true }), ...waiting });
    await assertFails(draw('olga', ['ana']));
  });

  it('has to say how many names there were and how many were picked', async () => {
    await database.given({ [swim]: closedEvent({ waitingCount: 3 }), ...waiting });
    const drawnAt = serverTimestamp();
    await assertFails(draw('olga', ['ana'], { drawnAt, drawnFrom: 300 }));
    await assertFails(draw('olga', ['ana'], { drawnAt, drawnNames: 2 }));
    await assertSucceeds(draw('olga', ['ana'], { drawnAt }));
    await assertFails(updateDoc(doc(database.as('olga'), swim), { drawnFrom: 300 }));
    await assertFails(updateDoc(doc(database.as('olga'), swim), { drawnNames: 2 }));
  });

  it('can’t be hidden afterwards', async () => {
    await database.given({ [swim]: drawnEvent() });
    await assertFails(updateDoc(doc(database.as('olga'), swim), { drawnAt: null }));
    await assertFails(updateDoc(doc(database.as('olga'), swim), { drawnAt: serverTimestamp() }));
  });

  it('handles fifty names at once', async () => {
    const names = Array.from({ length: 50 }, (_, index) => `person${index}`);
    const entries = Object.fromEntries(names.map(name => [entryOf(name), entry(name, name)]));
    await database.given({ [swim]: closedEvent({ waitingCount: 50, spots: 50 }), ...entries });
    await assertSucceeds(draw('olga', names, { drawnAt: serverTimestamp() }, 50));
  });

  it('handles a thousand names at once', async () => {
    const names = Array.from({ length: 1000 }, (_, index) => `person${index}`);
    const entries = Object.fromEntries(names.map(name => [entryOf(name), entry(name, name)]));
    await database.given({ [swim]: closedEvent({ waitingCount: 1000, spots: 1000 }), ...entries });
    await assertSucceeds(draw('olga', names, { drawnAt: serverTimestamp() }, 1000));
  });

  it('can’t change how long people have after they were picked', async () => {
    await database.given({ [swim]: drawnEvent() });
    await assertFails(updateDoc(doc(database.as('olga'), swim), { answerDays: 1 }));
  });
});

describe('answering', () => {
  const givenPicked = (changes, event) => database.given({ [swim]: drawnEvent(event), [entryOf('ana')]: picked(changes) });

  it('accepts a spot', async () => {
    await givenPicked();
    await assertSucceeds(answer('ana', accepted));
  });

  it('can’t be done by someone who wasn’t picked', async () => {
    await database.given({ [swim]: drawnEvent(), ...waiting });
    await assertFails(answer('ana', accepted));
  });

  it('can’t be done for someone else', async () => {
    await givenPicked();
    await assertFails(updateDoc(doc(database.as('ben'), entryOf('ana')), accepted));
    await assertFails(updateDoc(doc(database.as('olga'), entryOf('ana')), accepted));
  });

  it('still works just before time runs out', async () => {
    await givenPicked({ selectedAt: fromNow(-3 * DAY + 30_000) });
    await assertSucceeds(answer('ana', accepted));
  });

  it('is refused just after time runs out', async () => {
    await givenPicked({ selectedAt: fromNow(-3 * DAY - 1_000) });
    await assertFails(answer('ana', accepted));
  });

  it('is refused once the event was removed', async () => {
    await givenPicked({}, { removed: true });
    await assertFails(answer('ana', accepted));
  });

  it('records the real time and nothing else', async () => {
    await givenPicked();
    await assertFails(answer('ana', { ...accepted, answeredAt: fromNow(-DAY) }));
    await assertFails(answer('ana', { ...accepted, selectedAt: serverTimestamp() }));
    await assertFails(answer('ana', { ...declined, answeredAt: fromNow(-DAY) }, -1));
    await assertFails(answer('ana', { ...declined, selectedAt: serverTimestamp() }, -1));
    await assertFails(answer('ana', { ...declined, cancelledBy: 'ORGANIZER' }, -1));
  });

  it('gives the spot back when someone declines', async () => {
    await givenPicked();
    await assertFails(answer('ana', declined));
    await assertSucceeds(answer('ana', declined, -1));
  });

  it('can be undone after accepting', async () => {
    await givenPicked({ status: 'ENROLLED', answeredAt: fromNow(-1_000) });
    await assertSucceeds(answer('ana', undone));
  });

  it('can be undone after declining, while the spot is free', async () => {
    await givenPicked({ status: 'CANCELLED', answeredAt: fromNow(-1_000), cancelledBy: 'ENTRANT' }, { takenSpots: 1 });
    await assertSucceeds(answer('ana', { ...undone, cancelledBy: null }, 1));
  });

  it('can’t be undone once time has run out', async () => {
    const late = { selectedAt: fromNow(-3 * DAY - 1_000), answeredAt: fromNow(-DAY) };
    await givenPicked({ ...late, status: 'ENROLLED' });
    await assertFails(answer('ana', undone));
    await givenPicked({ ...late, status: 'CANCELLED', cancelledBy: 'ENTRANT' });
    await assertFails(answer('ana', { ...undone, cancelledBy: null }, 1));
  });

  it('is undone completely or not at all', async () => {
    await givenPicked({ status: 'ENROLLED', answeredAt: fromNow(-1_000) });
    await assertFails(answer('ana', { status: 'SELECTED' }));
    await assertFails(answer('ana', { ...undone, selectedAt: serverTimestamp() }));
    await givenPicked({ status: 'CANCELLED', answeredAt: fromNow(-1_000), cancelledBy: 'ENTRANT' });
    await assertFails(answer('ana', { ...undone, cancelledBy: null }));
    await assertFails(answer('ana', undone, 1));
    await assertFails(answer('ana', { status: 'SELECTED', cancelledBy: null }, 1));
    await assertFails(answer('ana', { ...undone, cancelledBy: null, selectedAt: serverTimestamp() }, 1));
  });

  it('can’t be undone after someone else got the spot', async () => {
    await givenPicked({ status: 'CANCELLED', answeredAt: fromNow(-1_000), cancelledBy: 'ENTRANT' }, { takenSpots: 2 });
    await assertFails(answer('ana', { ...undone, cancelledBy: null }, 1));
  });
});

describe('turning over the result', () => {
  const firstDraw = fromNow(-DAY);
  const latestDraw = fromNow(-DAY / 2);
  const turn = (uid, seenDrawAt, changes = {}) => updateDoc(doc(database.as(uid), entryOf('ana')), { seenDrawAt, ...changes });
  const givenAna = (changes, event) => database.given({
    [swim]: drawnEvent({ waitingCount: 1, drawnAt: latestDraw, ...event }),
    [entryOf('ana')]: entry('ana', 'Ana', changes),
  });

  it('works for someone who was picked', async () => {
    await givenAna({ status: 'SELECTED', selectedAt: latestDraw });
    await assertSucceeds(turn('ana', latestDraw));
  });

  it('works for someone who wasn’t picked', async () => {
    await givenAna();
    await assertSucceeds(turn('ana', latestDraw));
  });

  it('works again after a replacement draw', async () => {
    await givenAna({ seenDrawAt: firstDraw });
    await assertSucceeds(turn('ana', latestDraw));
  });

  it('is refused when names were drawn again in the meantime', async () => {
    await givenAna();
    await assertFails(turn('ana', firstDraw));
    await givenAna({ status: 'SELECTED', selectedAt: latestDraw });
    await assertFails(turn('ana', firstDraw));
  });

  it('stays about the draw that picked them, whatever is drawn later', async () => {
    await givenAna({ status: 'SELECTED', selectedAt: firstDraw });
    await assertFails(turn('ana', latestDraw));
    await assertSucceeds(turn('ana', firstDraw));
  });

  it('needs a draw', async () => {
    await givenAna({}, { drawnAt: null, takenSpots: 0 });
    await assertFails(turn('ana', serverTimestamp()));
    await assertFails(turn('ana', null));
  });

  it('can’t be undone, or change anything else', async () => {
    await givenAna({ seenDrawAt: latestDraw });
    await assertFails(turn('ana', null));
    await givenAna();
    await assertFails(turn('ana', latestDraw, { status: 'SELECTED', selectedAt: latestDraw }));
  });

  it('is only for the person themselves', async () => {
    await givenAna();
    await assertFails(turn('ben', latestDraw));
    await assertFails(turn('olga', latestDraw));
  });
});

describe('cancelling someone who didn’t sign up', () => {
  const cancel = (uid, cancelledBy) => {
    const phone = database.as(uid);
    return writeBatch(phone)
      .update(doc(phone, entryOf('ana')), { status: 'CANCELLED', cancelledBy })
      .update(doc(phone, swim), { takenSpots: increment(-1) })
      .commit();
  };

  it('works for the organizer only', async () => {
    await database.given({ [swim]: drawnEvent(), [entryOf('ana')]: picked() });
    await assertFails(cancel('ben', 'ORGANIZER'));
    await assertSucceeds(cancel('olga', 'ORGANIZER'));
  });

  it('only says someone didn’t answer once their time is up', async () => {
    await database.given({ [swim]: drawnEvent(), [entryOf('ana')]: picked() });
    await assertFails(cancel('olga', 'NO_ANSWER'));
    await database.given({ [entryOf('ana')]: picked({ selectedAt: fromNow(-4 * DAY) }) });
    await assertSucceeds(cancel('olga', 'NO_ANSWER'));
  });

  it('can’t change anything else', async () => {
    await database.given({ [swim]: drawnEvent(), [entryOf('ana')]: picked() });
    await assertFails(updateDoc(doc(database.as('olga'), entryOf('ana')), { status: 'CANCELLED', cancelledBy: 'ORGANIZER', name: 'Nobody' }));
  });

  it('can’t be undone by the person who was cancelled', async () => {
    await database.given({ [swim]: drawnEvent({ takenSpots: 0 }), [entryOf('ana')]: picked({ status: 'CANCELLED', cancelledBy: 'ORGANIZER' }) });
    await assertFails(answer('ana', { ...undone, cancelledBy: null }, 1));
  });

  it('can’t take away a spot someone already accepted', async () => {
    await database.given({ [swim]: drawnEvent(), [entryOf('ana')]: picked({ status: 'ENROLLED', answeredAt: fromNow(-1_000) }) });
    await assertFails(cancel('olga', 'ORGANIZER'));
  });
});

describe('the lists of people', () => {
  it('are for organizers and admins', async () => {
    await database.given({ [swim]: closedEvent({ waitingCount: 3 }), 'admins/amir': {}, 'users/ana': profile('Ana'), ...waiting });
    await assertSucceeds(getDocs(collection(database.as('olga'), `${swim}/entries`)));
    await assertSucceeds(getDocs(collection(database.as('amir'), `${swim}/entries`)));
    await assertFails(getDocs(collection(database.as('ana'), `${swim}/entries`)));
  });
});
