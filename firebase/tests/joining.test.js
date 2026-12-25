import { describe, it } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { collection, collectionGroup, deleteDoc, doc, GeoPoint, getDoc, getDocs, increment, query, serverTimestamp, setDoc, updateDoc, where, writeBatch } from 'firebase/firestore';
import { DAY, closedEvent, entry, fromNow, invite, joining, openEvent, profile, startDatabase } from './setup.js';

const database = startDatabase('joining');

const people = { 'users/ana': profile('Ana'), 'users/ben': profile('Ben'), 'users/olga': profile('Olga') };
const given = documents => database.given({ ...people, ...documents });

/** Joins the way the app does: the entry and the count are saved together. */
const join = (uid, name, changes, token) => {
  const phone = database.as(uid, token);
  return writeBatch(phone)
    .set(doc(phone, `events/swim/entries/${uid}`), joining(uid, name, changes))
    .update(doc(phone, 'events/swim'), { waitingCount: increment(1) })
    .commit();
};

const leave = (uid, count) => {
  const phone = database.as(uid);
  return writeBatch(phone)
    .delete(doc(phone, `events/swim/entries/${uid}`))
    .update(doc(phone, 'events/swim'), count)
    .commit();
};

describe('joining the draw', () => {
  it('works while registration is open', async () => {
    await given({ 'events/swim': openEvent() });
    await assertSucceeds(join('ana', 'Ana'));
  });

  it('is refused just before registration opens', async () => {
    await given({ 'events/swim': openEvent({ registrationOpensAt: fromNow(30_000) }) });
    await assertFails(join('ana', 'Ana'));
  });

  it('is refused just after registration closes', async () => {
    await given({ 'events/swim': openEvent({ registrationClosesAt: fromNow(-1_000) }) });
    await assertFails(join('ana', 'Ana'));
  });

  it('works for the last place on the waiting list, then stops', async () => {
    await given({ 'events/swim': openEvent({ waitingListLimit: 1 }) });
    await assertSucceeds(join('ana', 'Ana'));
    await assertFails(join('ben', 'Ben'));
  });

  it('can’t be done twice', async () => {
    await given({ 'events/swim': openEvent() });
    await join('ana', 'Ana');
    await assertFails(join('ana', 'Ana'));
  });

  it('can’t be done for someone else', async () => {
    await given({ 'events/swim': openEvent() });
    const phone = database.as('ana');
    await assertFails(writeBatch(phone)
      .set(doc(phone, 'events/swim/entries/ben'), joining('ben', 'Ben'))
      .update(doc(phone, 'events/swim'), { waitingCount: increment(1) })
      .commit());
  });

  it('needs a profile with the same name and email', async () => {
    await given({ 'events/swim': openEvent() });
    await assertFails(join('cara', 'Cara'));
    await assertFails(join('ana', 'Somebody else'));
  });

  it('can’t skip the count, or change the count without joining', async () => {
    await given({ 'events/swim': openEvent() });
    await assertFails(setDoc(doc(database.as('ana'), 'events/swim/entries/ana'), joining('ana', 'Ana')));
    await assertFails(updateDoc(doc(database.as('ana'), 'events/swim'), { waitingCount: 40 }));
  });

  it('can’t change the number of taken spots on the way', async () => {
    await given({ 'events/swim': openEvent() });
    const phone = database.as('ana');
    await assertFails(writeBatch(phone)
      .set(doc(phone, 'events/swim/entries/ana'), joining('ana', 'Ana'))
      .update(doc(phone, 'events/swim'), { waitingCount: increment(1), takenSpots: 2 })
      .commit());
  });

  it('can’t start as already picked', async () => {
    await given({ 'events/swim': openEvent() });
    await assertFails(join('ana', 'Ana', { status: 'SELECTED' }));
  });

  it('is refused for the organizers of the event', async () => {
    await given({ 'events/swim': openEvent({ organizerIds: ['olga', 'ben'] }) });
    await assertFails(join('olga', 'Olga'));
    await assertFails(join('ben', 'Ben'));
  });

  it('is refused once the event was removed', async () => {
    await given({ 'events/swim': openEvent({ removed: true }), 'events/swim/invites/ana': invite('ana', 'Ana', 'WAITING_LIST') });
    await assertFails(join('ana', 'Ana'));
  });

  it('needs a location only when the organizer asks for one', async () => {
    await given({ 'events/swim': openEvent({ needsLocation: true }) });
    await assertFails(join('ana', 'Ana'));
    await assertSucceeds(join('ana', 'Ana', { location: new GeoPoint(53.5, -113.5) }));
  });

  it('never stores a location nobody asked for', async () => {
    await given({ 'events/swim': openEvent() });
    await assertFails(join('ana', 'Ana', { location: new GeoPoint(53.5, -113.5) }));
  });
});

describe('leaving the draw', () => {
  it('removes the entry and lowers the count', async () => {
    await given({ 'events/swim': openEvent({ waitingCount: 1 }), 'events/swim/entries/ana': entry('ana', 'Ana') });
    await assertSucceeds(leave('ana', { waitingCount: increment(-1) }));
  });

  it('can’t leave the count wrong', async () => {
    await given({ 'events/swim': openEvent({ waitingCount: 1 }), 'events/swim/entries/ana': entry('ana', 'Ana') });
    await assertFails(deleteDoc(doc(database.as('ana'), 'events/swim/entries/ana')));
    await assertFails(leave('ana', { waitingCount: increment(-5) }));
  });

  it('gives back the spot of someone who was picked and deletes their profile', async () => {
    await given({
      'events/swim': closedEvent({ takenSpots: 1, drawnAt: fromNow(-DAY) }),
      'events/swim/entries/ana': entry('ana', 'Ana', { status: 'SELECTED', selectedAt: fromNow(-DAY) }),
    });
    await assertFails(leave('ana', { waitingCount: increment(-1) }));
    await assertSucceeds(leave('ana', { takenSpots: increment(-1) }));
  });
});

describe('invite-only events', () => {
  const swim = 'events/swim';
  const hidden = openEvent({ inviteOnly: true });

  const acceptInvite = (uid, name) => {
    const phone = database.as(uid);
    return writeBatch(phone)
      .update(doc(phone, `${swim}/invites/${uid}`), { status: 'ACCEPTED', answeredAt: serverTimestamp() })
      .set(doc(phone, `${swim}/entries/${uid}`), joining(uid, name))
      .update(doc(phone, swim), { waitingCount: increment(1) })
      .commit();
  };

  it('are hidden from people who weren’t invited', async () => {
    await given({ [swim]: hidden, [`${swim}/invites/ana`]: invite('ana', 'Ana', 'WAITING_LIST') });
    await assertSucceeds(getDoc(doc(database.as('ana'), swim)));
    await assertFails(getDoc(doc(database.as('ben'), swim)));
  });

  it('never show up in the public list', async () => {
    await given({ [swim]: hidden });
    const events = collection(database.as('ben'), 'events');
    await assertFails(getDocs(events));
    await assertSucceeds(getDocs(query(events, where('inviteOnly', '==', false), where('removed', '==', false))));
  });

  it('can only be joined by accepting an invite', async () => {
    await given({ [swim]: hidden, [`${swim}/invites/ana`]: invite('ana', 'Ana', 'WAITING_LIST') });
    await assertFails(join('ben', 'Ben'));
    await assertFails(join('ana', 'Ana'));
    await assertSucceeds(acceptInvite('ana', 'Ana'));
  });

  it('let people say no', async () => {
    await given({ [swim]: hidden, [`${swim}/invites/ana`]: invite('ana', 'Ana', 'WAITING_LIST') });
    await assertSucceeds(updateDoc(doc(database.as('ana'), `${swim}/invites/ana`), { status: 'DECLINED', answeredAt: serverTimestamp() }));
  });

  it('can’t be answered twice, or with a made-up time', async () => {
    const answer = changes => updateDoc(doc(database.as('ana'), `${swim}/invites/ana`), { status: 'DECLINED', answeredAt: serverTimestamp(), ...changes });
    await given({ [swim]: hidden, [`${swim}/invites/ana`]: invite('ana', 'Ana', 'WAITING_LIST') });
    await assertFails(answer({ answeredAt: fromNow(-DAY) }));
    await database.given({ [`${swim}/invites/ana`]: invite('ana', 'Ana', 'WAITING_LIST', { status: 'ACCEPTED' }) });
    await assertFails(answer());
  });

  it('can’t be accepted without joining', async () => {
    await given({ [swim]: hidden, [`${swim}/invites/ana`]: invite('ana', 'Ana', 'WAITING_LIST') });
    await assertFails(updateDoc(doc(database.as('ana'), `${swim}/invites/ana`), { status: 'ACCEPTED', answeredAt: serverTimestamp() }));
  });
});

describe('events for people with a verified account', () => {
  const verifiedOnly = changes => ({ 'events/swim': openEvent({ verifiedOnly: true, ...changes }) });
  const confirmed = { email: 'ana@example.com', email_verified: true };
  const notConfirmed = { email: 'ana@example.com', email_verified: false };
  const google = { firebase: { sign_in_provider: 'anonymous', identities: { 'google.com': ['1234'] } } };

  it('can be seen by everyone', async () => {
    await given(verifiedOnly());
    await assertSucceeds(getDoc(doc(database.as('ana'), 'events/swim')));
  });

  it('can’t be joined with only the phone’s own account', async () => {
    await given(verifiedOnly());
    await assertFails(join('ana', 'Ana'));
  });

  it('can’t be joined before the email is confirmed', async () => {
    await given(verifiedOnly());
    await assertFails(join('ana', 'Ana', {}, notConfirmed));
  });

  it('can be joined with any confirmed email', async () => {
    await given(verifiedOnly());
    await assertSucceeds(join('ana', 'Ana', {}, confirmed));
  });

  it('can be joined with a Google account', async () => {
    await given(verifiedOnly());
    await assertSucceeds(join('ana', 'Ana', {}, google));
  });

  it('don’t open to someone just because their invite was accepted', async () => {
    await given({
      ...verifiedOnly({ inviteOnly: true }),
      'events/swim/invites/ana': invite('ana', 'Ana', 'WAITING_LIST', { status: 'ACCEPTED' }),
    });
    await assertFails(join('ana', 'Ana'));
    await assertSucceeds(join('ana', 'Ana', {}, confirmed));
  });

  it('keep the people who joined before the switch was turned on', async () => {
    await given({ 'events/swim': openEvent({ waitingCount: 1 }), 'events/swim/entries/ana': entry('ana', 'Ana') });
    await assertSucceeds(updateDoc(doc(database.as('olga'), 'events/swim'), { verifiedOnly: true }));
    await assertSucceeds(getDoc(doc(database.as('ana'), 'events/swim/entries/ana')));
  });

  it('let someone who was picked accept, whatever account they have', async () => {
    await given({
      'events/swim': closedEvent({ verifiedOnly: true, takenSpots: 1, drawnAt: fromNow(-DAY) }),
      'events/swim/entries/ana': entry('ana', 'Ana', { status: 'SELECTED', selectedAt: fromNow(-DAY) }),
    });
    await assertSucceeds(updateDoc(doc(database.as('ana'), 'events/swim/entries/ana'), { status: 'ENROLLED', answeredAt: serverTimestamp() }));
  });
});

describe('my events', () => {
  it('shows my own entries across every event, and nobody else’s', async () => {
    await given({ 'events/swim': openEvent({ waitingCount: 1 }), 'events/swim/entries/ana': entry('ana', 'Ana') });
    const entriesOf = (viewer, uid) =>
      getDocs(query(collectionGroup(database.as(viewer), 'entries'), where('userId', '==', uid)));
    await assertSucceeds(entriesOf('ana', 'ana'));
    await assertFails(entriesOf('ben', 'ana'));
  });

  it('stays readable after the event was removed', async () => {
    await given({ 'events/swim': openEvent({ removed: true }), 'events/swim/entries/ana': entry('ana', 'Ana') });
    await assertSucceeds(getDoc(doc(database.as('ana'), 'events/swim')));
    await assertFails(getDoc(doc(database.as('ben'), 'events/swim')));
  });

  it('follows a new name and email', async () => {
    await given({
      'users/ana': profile('Ana', { email: 'new@example.com' }),
      'events/swim': openEvent({ waitingCount: 1 }),
      'events/swim/entries/ana': entry('ana', 'Ana'),
    });
    await assertSucceeds(updateDoc(doc(database.as('ana'), 'events/swim/entries/ana'), { email: 'new@example.com' }));
    await assertFails(updateDoc(doc(database.as('ana'), 'events/swim/entries/ana'), { email: 'other@example.com' }));
  });

  it('answers a code for an event that doesn’t exist', async () => {
    await assertSucceeds(getDoc(doc(database.as('ana'), 'events/nothing-here')));
  });
});
