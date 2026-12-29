import { describe, it } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { deleteDoc, doc, getDoc, increment, serverTimestamp, setDoc, updateDoc, writeBatch } from 'firebase/firestore';
import { DAY, closedEvent, entry, fromNow, invite, openEvent, profile, startDatabase } from './setup.js';

// Ana used her phone without an account, and now logs in to one she made earlier. "phone" is the ID she used
// until now, and "ana" is her account.

const database = startDatabase('moving');
const swim = 'events/swim';
const HOUR = DAY / 24;

const onlyAPhone = { firebase: { sign_in_provider: 'anonymous', identities: {} } };
const loggedIn = { email: 'ana@example.com', email_verified: true };
const phone = () => database.as('phone', onlyAPhone);
const ana = () => database.as('ana', loggedIn);

const people = {
  'users/phone': profile('Ana', { email: 'ana.phone@example.com' }),
  'users/ana': profile('Ana Osei', { email: 'ana@example.com' }),
  'users/olga': profile('Olga'),
};
const bothAgreed = {
  'moves/phone': { to: 'ana', agreedAt: fromNow(-1000) },
  'moves/ana': { from: 'phone', agreedAt: fromNow(-1000) },
};
const given = documents => database.given({ ...people, ...bothAgreed, ...documents });

const joinedAt = fromNow(-3 * DAY);
const phonesEntry = changes => entry('phone', 'Ana', { email: 'ana.phone@example.com', joinedAt, ...changes });
const anasEntry = changes => entry('ana', 'Ana Osei', { email: 'ana@example.com', ...changes });
/** The phone's entry the way it looks once it belongs to the account. */
const moved = changes => ({ ...changes, userId: 'ana', name: 'Ana Osei', email: 'ana@example.com' });

const waiting = {};
const picked = { status: 'SELECTED', selectedAt: fromNow(-DAY) };
const going = { status: 'ENROLLED', selectedAt: fromNow(-DAY), answeredAt: fromNow(-HOUR) };
const declined = { status: 'CANCELLED', selectedAt: fromNow(-DAY), answeredAt: fromNow(-HOUR), cancelledBy: 'ENTRANT' };

const drawn = changes => closedEvent({ spots: 5, waitingCount: 4, takenSpots: 3, drawnAt: fromNow(-DAY), ...changes });

/** Deletes the phone's entry as Ana, together with what [others] adds. */
const takeOver = (others, as = ana()) => {
  const batch = writeBatch(as).delete(doc(as, `${swim}/entries/phone`));
  others?.(batch, as);
  return batch.commit();
};

describe('agreeing to move', () => {
  const agree = (as, uid, fields) => setDoc(doc(as, `moves/${uid}`), { agreedAt: serverTimestamp(), ...fields });

  it('is done by the phone and by the account, each for itself', async () => {
    await assertSucceeds(agree(phone(), 'phone', { to: 'ana' }));
    await assertSucceeds(agree(ana(), 'ana', { from: 'phone' }));
    await assertFails(agree(ana(), 'phone', { to: 'ana' }));
    await assertFails(agree(phone(), 'ana', { from: 'phone' }));
  });

  it('can’t give away an account', async () => {
    await assertFails(agree(ana(), 'ana', { to: 'ben' }));
    const withGoogle = { firebase: { sign_in_provider: 'google.com', identities: { 'google.com': ['1'] } } };
    await assertFails(agree(database.as('ana', withGoogle), 'ana', { to: 'ben' }));
  });

  it('works for a phone with an email that was never confirmed', async () => {
    const mistyped = { email: 'ana@exmaple.com', email_verified: false, firebase: { sign_in_provider: 'password', identities: {} } };
    await assertSucceeds(agree(database.as('phone', mistyped), 'phone', { to: 'ana' }));
  });

  it('needs an account that was confirmed', async () => {
    await assertFails(agree(phone(), 'phone', { from: 'ben' }));
    await assertFails(agree(database.as('ana', { ...loggedIn, email_verified: false }), 'ana', { from: 'phone' }));
  });

  it('can’t be dated later, or say both things', async () => {
    await assertFails(agree(phone(), 'phone', { to: 'ana', agreedAt: fromNow(DAY) }));
    await assertFails(agree(ana(), 'ana', { from: 'phone', to: 'phone' }));
    await assertFails(agree(ana(), 'ana', { from: 'ana' }));
    await assertFails(agree(phone(), 'phone', {}));
  });

  it('is private, and can be taken back', async () => {
    await given({});
    await assertFails(getDoc(doc(ana(), 'moves/phone')));
    await assertFails(deleteDoc(doc(ana(), 'moves/phone')));
    await assertSucceeds(getDoc(doc(phone(), 'moves/phone')));
    await assertSucceeds(deleteDoc(doc(phone(), 'moves/phone')));
  });
});

describe('an entry that moves to the account', () => {
  const move = (old, changes) => takeOver((batch, as) => batch.set(doc(as, `${swim}/entries/ana`), moved({ ...old, ...changes })));

  for (const [name, status] of Object.entries({ waiting, picked, going, declined })) {
    it(`works after registration closed for someone who is ${name}`, async () => {
      const old = phonesEntry(status);
      await given({ [swim]: drawn(), [`${swim}/entries/phone`]: old });
      await assertSucceeds(move(old));
    });
  }

  it('needs both to agree, on each other, in the last hour', async () => {
    const old = phonesEntry(picked);
    const refused = [
      { 'moves/phone': { agreedAt: fromNow(0) } },
      { 'moves/ana': { agreedAt: fromNow(0) } },
      { 'moves/phone': { to: 'ben', agreedAt: fromNow(0) } },
      { 'moves/ana': { from: 'ben', agreedAt: fromNow(0) } },
      { 'moves/phone': { to: 'ana', agreedAt: fromNow(-HOUR - 1000) } },
    ];
    for (const agreement of refused) {
      await given({ [swim]: drawn(), [`${swim}/entries/phone`]: old, ...agreement });
      await assertFails(move(old));
    }
    await given({ [swim]: drawn(), [`${swim}/entries/phone`]: old, 'moves/phone': { to: 'ana', agreedAt: fromNow(-HOUR + 60_000) } });
    await assertSucceeds(move(old));
  });

  it('can’t be taken by anyone else', async () => {
    const old = phonesEntry(picked);
    await given({ [swim]: drawn(), [`${swim}/entries/phone`]: old, 'users/ben': profile('Ben') });
    const ben = database.as('ben', { email: 'ben@example.com', email_verified: true });
    await assertSucceeds(setDoc(doc(ben, 'moves/ben'), { from: 'phone', agreedAt: serverTimestamp() }));
    const bens = { ...old, userId: 'ben', name: 'Ben', email: 'ben@example.com' };
    await assertFails(takeOver((batch, as) => batch.set(doc(as, `${swim}/entries/ben`), bens), ben));
    await assertFails(takeOver(batch => batch.update(doc(ben, swim), { takenSpots: increment(-1) }), ben));
  });

  it('keeps everything it had, like the time left to answer', async () => {
    const old = phonesEntry(picked);
    await given({ [swim]: drawn(), [`${swim}/entries/phone`]: old });
    await assertFails(move(old, { selectedAt: fromNow(0) }));
    await assertFails(move(old, { joinedAt: fromNow(-9 * DAY) }));
    await assertFails(move(old, going));
    const wrongId = { ...moved(old), userId: 'ben' };
    await assertFails(takeOver((batch, as) => batch.set(doc(as, `${swim}/entries/ana`), wrongId)));
    await assertSucceeds(move(old));
  });

  it('stays turned over', async () => {
    const seen = phonesEntry({ ...picked, seenDrawAt: picked.selectedAt });
    await given({ [swim]: drawn(), [`${swim}/entries/phone`]: seen });
    await assertFails(move(seen, { seenDrawAt: null }));
    await assertSucceeds(move(seen));
  });

  it('can’t be turned over by moving it', async () => {
    const faceDown = phonesEntry(picked);
    await given({ [swim]: drawn(), [`${swim}/entries/phone`]: faceDown });
    await assertFails(move(faceDown, { seenDrawAt: picked.selectedAt }));
    await assertSucceeds(move(faceDown));
  });

  it('uses the account’s own name and email', async () => {
    const old = phonesEntry();
    await given({ [swim]: drawn(), [`${swim}/entries/phone`]: old });
    await assertFails(takeOver((batch, as) => batch.set(doc(as, `${swim}/entries/ana`), { ...old, userId: 'ana' })));
  });

  it('can’t stay behind as well, or change the counts', async () => {
    const old = phonesEntry(picked);
    await given({ [swim]: drawn(), [`${swim}/entries/phone`]: old });
    await assertFails(setDoc(doc(ana(), `${swim}/entries/ana`), moved(old)));
    for (const counts of [{ waitingCount: increment(1) }, { waitingCount: increment(-1) }, { takenSpots: increment(-1) }]) {
      await assertFails(takeOver((batch, as) => batch.set(doc(as, `${swim}/entries/ana`), moved(old)).update(doc(as, swim), counts)));
    }
  });
});

describe('when both are in the same draw', () => {
  const both = (phones, accounts) => given({
    [swim]: drawn(),
    [`${swim}/entries/phone`]: phonesEntry(phones),
    [`${swim}/entries/ana`]: anasEntry(accounts),
  });
  const keepAccounts = counts => takeOver((batch, as) => counts && batch.update(doc(as, swim), counts));
  const keepPhones = (phones, counts) => takeOver((batch, as) => {
    batch.set(doc(as, `${swim}/entries/ana`), moved(phonesEntry(phones)));
    if (counts) batch.update(doc(as, swim), counts);
  });
  const oneLessWaiting = { waitingCount: increment(-1) };
  const oneSpotFree = { takenSpots: increment(-1) };

  it('the account’s entry stays, and the phone’s place is free', async () => {
    for (const [phones, right, wrong] of [[waiting, oneLessWaiting, oneSpotFree], [picked, oneSpotFree, oneLessWaiting], [going, oneSpotFree, oneLessWaiting]]) {
      await both(phones, going);
      await assertFails(keepAccounts());
      await assertFails(keepAccounts(wrong));
      await assertFails(keepAccounts({ ...oneLessWaiting, ...oneSpotFree }));
      await assertSucceeds(keepAccounts(right));
    }
  });

  it('the counts only change when an entry really goes, and nothing else does', async () => {
    await both(picked, waiting);
    await assertFails(updateDoc(doc(ana(), swim), oneSpotFree));
    await assertFails(keepAccounts({ ...oneSpotFree, spots: 500 }));
    await assertSucceeds(keepAccounts(oneSpotFree));
    await assertFails(updateDoc(doc(ana(), swim), oneSpotFree));
  });

  it('a spot that was already given up isn’t counted twice', async () => {
    await both(declined, waiting);
    await assertFails(keepAccounts(oneSpotFree));
    await assertSucceeds(keepAccounts());
  });

  it('an accepted spot wins from the account’s entry', async () => {
    for (const [accounts, right, wrong] of [[waiting, oneLessWaiting, oneSpotFree], [picked, oneSpotFree, oneLessWaiting]]) {
      await both(going, accounts);
      await assertFails(keepPhones(going));
      await assertFails(keepPhones(going, wrong));
      await assertSucceeds(keepPhones(going, right));
    }
    await both(going, declined);
    await assertFails(keepPhones(going, oneSpotFree));
    await assertSucceeds(keepPhones(going));
  });

  it('nothing else wins from the account’s entry', async () => {
    await both(picked, waiting);
    await assertFails(keepPhones(picked, oneLessWaiting));
    await both(waiting, declined);
    await assertFails(keepPhones(waiting));
    await both(going, going);
    await assertFails(keepPhones(going, oneSpotFree));
  });

  it('they can’t both leave for the price of one', async () => {
    await both(waiting, waiting);
    await assertFails(takeOver((batch, as) => batch.delete(doc(as, `${swim}/entries/ana`)).update(doc(as, swim), oneLessWaiting)));
  });
});

describe('events the phone organizes', () => {
  const move = changes => updateDoc(doc(ana(), swim), changes);
  const owned = changes => openEvent({ ownerId: 'phone', ownerName: 'Ana', organizerIds: ['phone', 'omar'], ...changes });
  const asOwner = { ownerId: 'ana', ownerName: 'Ana Osei', organizerIds: ['ana', 'omar'] };

  it('go to the account, which becomes the owner', async () => {
    await given({ [swim]: owned() });
    await assertFails(move({ ...asOwner, ownerName: 'City of Edmonton' }));
    await assertFails(move({ ...asOwner, organizerIds: ['ana'] }));
    await assertFails(move({ ...asOwner, organizerIds: ['ana', 'phone', 'omar'] }));
    await assertFails(move({ ...asOwner, spots: 500 }));
    await assertSucceeds(move(asOwner));
  });

  it('stay where they are when the phone didn’t agree', async () => {
    await given({ [swim]: owned(), 'moves/phone': { to: 'ben', agreedAt: fromNow(0) } });
    await assertFails(move(asOwner));
  });

  it('can’t be taken from someone else', async () => {
    await given({ [swim]: openEvent() });
    await assertFails(move({ ownerId: 'ana', ownerName: 'Ana Osei', organizerIds: ['ana'] }));
    await assertFails(move({ organizerIds: ['olga', 'ana'] }));
  });

  it('keep their owner when the phone only helped', async () => {
    await given({ [swim]: openEvent({ organizerIds: ['olga', 'phone', 'omar'] }) });
    await assertFails(move(asOwner));
    await assertFails(move({ organizerIds: ['ana', 'olga', 'omar'] }));
    await assertFails(move({ organizerIds: ['olga', 'omar', 'ana'], ownerName: 'Ana Osei' }));
    await assertFails(move({ organizerIds: ['olga', 'omar', 'ana'], waitingCount: 1 }));
    await assertSucceeds(move({ organizerIds: ['olga', 'omar', 'ana'] }));
  });

  it('don’t get the same person twice', async () => {
    await given({ [swim]: owned({ organizerIds: ['phone', 'omar', 'ana'] }) });
    await assertFails(move({ ...asOwner, organizerIds: ['ana', 'omar', 'ana'] }));
    await assertSucceeds(move(asOwner));
    await given({ [swim]: openEvent({ organizerIds: ['olga', 'ana', 'phone'] }) });
    await assertSucceeds(move({ organizerIds: ['olga', 'ana'] }));
  });

  it('take the account out of their draw, and free its place', async () => {
    const leaveAndMove = counts => {
      const as = ana();
      return writeBatch(as).delete(doc(as, `${swim}/entries/ana`)).update(doc(as, swim), { ...asOwner, ...counts }).commit();
    };
    const spotOf = changes => given({ [swim]: owned({ spots: 5, waitingCount: 4, takenSpots: 3 }), [`${swim}/entries/ana`]: anasEntry(changes) });
    await spotOf(waiting);
    await assertFails(move(asOwner));
    await assertFails(move({ ...asOwner, waitingCount: increment(-1) }));
    await assertFails(leaveAndMove({}));
    await assertSucceeds(leaveAndMove({ waitingCount: increment(-1) }));
    await spotOf(going);
    await assertFails(leaveAndMove({ waitingCount: increment(-1) }));
    await assertSucceeds(leaveAndMove({ takenSpots: increment(-1) }));
  });

  it('when the account organizes one the phone is in, the phone’s entry goes', async () => {
    const old = phonesEntry(picked);
    await given({ [swim]: drawn({ organizerIds: ['olga', 'ana'] }), [`${swim}/entries/phone`]: old });
    await assertFails(takeOver((batch, as) => batch.set(doc(as, `${swim}/entries/ana`), moved(old))));
    await assertFails(takeOver());
    await assertSucceeds(takeOver((batch, as) => batch.update(doc(as, swim), { takenSpots: increment(-1) })));
  });
});

describe('the rest of what the phone did', () => {
  it('an invite moves as it was', async () => {
    const old = invite('phone', 'Ana', 'WAITING_LIST');
    await given({ [swim]: openEvent({ inviteOnly: true }), [`${swim}/invites/phone`]: old });
    const move = changes => {
      const as = ana();
      return writeBatch(as)
        .set(doc(as, `${swim}/invites/ana`), { ...old, userId: 'ana', ...changes })
        .delete(doc(as, `${swim}/invites/phone`))
        .commit();
    };
    await assertFails(move({ kind: 'CO_ORGANIZER' }));
    await assertFails(move({ status: 'ACCEPTED' }));
    await assertFails(move({ userId: 'ben' }));
    await assertFails(setDoc(doc(ana(), `${swim}/invites/ana`), { ...old, userId: 'ana' }));
    await assertSucceeds(move({}));
  });

  it('an invite replaces one the account already answered', async () => {
    const old = invite('phone', 'Ana', 'WAITING_LIST');
    await given({
      [swim]: openEvent({ inviteOnly: true }),
      [`${swim}/invites/phone`]: old,
      [`${swim}/invites/ana`]: invite('ana', 'Ana Osei', 'WAITING_LIST', { status: 'DECLINED', answeredAt: fromNow(-HOUR) }),
    });
    const as = ana();
    await assertSucceeds(writeBatch(as)
      .set(doc(as, `${swim}/invites/ana`), { ...old, userId: 'ana' })
      .delete(doc(as, `${swim}/invites/phone`))
      .commit());
  });

  it('alerts move word for word, fifteen in one save', async () => {
    const alert = { kind: 'MESSAGE', eventId: 'swim', eventName: 'Learn to swim', text: 'Bring a towel.', logId: 'one', sentAt: fromNow(-DAY), readAt: null };
    const ids = Array.from({ length: 15 }, (_, index) => `alert${index}`);
    await given(Object.fromEntries(ids.map(id => [`users/phone/alerts/${id}`, alert])));
    const move = changes => {
      const as = ana();
      const batch = writeBatch(as);
      ids.forEach(id => batch.set(doc(as, `users/ana/alerts/${id}`), { ...alert, ...changes }).delete(doc(as, `users/phone/alerts/${id}`)));
      return batch.commit();
    };
    await assertFails(move({ text: 'You got a spot!' }));
    await assertFails(setDoc(doc(ana(), 'users/ana/alerts/new'), alert));
    await assertSucceeds(move({}));
  });

  it('alerts stay private when only one of them agreed', async () => {
    const alert = { kind: 'MESSAGE', eventId: 'swim', eventName: 'Learn to swim', text: 'Bring a towel.', logId: 'one', sentAt: fromNow(-DAY), readAt: null };
    await given({ 'users/phone/alerts/one': alert, 'moves/phone': { to: 'ben', agreedAt: fromNow(0) } });
    await assertFails(setDoc(doc(ana(), 'users/ana/alerts/one'), alert));
    await assertFails(deleteDoc(doc(ana(), 'users/phone/alerts/one')));
    await given({ 'moves/ana': { from: 'ben', agreedAt: fromNow(0) } });
    await assertFails(deleteDoc(doc(ana(), 'users/phone/alerts/one')));
  });

  it('comments follow their author, but never change what they say', async () => {
    const comment = { authorId: 'phone', authorName: 'Ana', text: 'Is parking free?', byOrganizer: false, createdAt: fromNow(-DAY) };
    await given({ [swim]: openEvent(), [`${swim}/comments/hers`]: comment, [`${swim}/comments/his`]: { ...comment, authorId: 'ben' } });
    const move = (id, changes) => updateDoc(doc(ana(), `${swim}/comments/${id}`), { authorId: 'ana', authorName: 'Ana Osei', ...changes });
    await assertFails(move('his', {}));
    await assertFails(move('hers', { text: 'Something else' }));
    await assertFails(move('hers', { authorName: 'Olga' }));
    await assertFails(move('hers', { authorId: 'ben' }));
    await assertSucceeds(move('hers', {}));
  });

  it('the account can’t read or change the phone’s profile', async () => {
    await given({});
    await assertFails(getDoc(doc(ana(), 'users/phone')));
    await assertFails(deleteDoc(doc(ana(), 'users/phone')));
  });
});
