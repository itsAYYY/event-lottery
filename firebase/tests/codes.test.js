import { describe, it } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { collection, deleteDoc, doc, getDoc, getDocs, increment, serverTimestamp, setDoc, updateDoc, writeBatch } from 'firebase/firestore';
import { DAY, entry, fromNow, invite, joining, MINUTE, openEvent, profile, startDatabase } from './setup.js';

const database = startDatabase('codes');
const swim = 'events/swim';
const secret = 'Qw3rTyUiOpAsDfGhJkL9';
const codePath = `${swim}/codes/${secret}`;
const people = { 'users/olga': profile('Olga'), 'users/ana': profile('Ana') };
const privateEvent = changes => openEvent({ inviteOnly: true, organizerIds: ['olga', 'omar'], ...changes });

const code = (changes = {}) => ({ createdBy: 'olga', eventName: 'Learn to swim', createdAt: fromNow(-MINUTE), ...changes });
const newCode = changes => code({ createdAt: serverTimestamp(), ...changes });

const given = (documents = {}) => database.given({ ...people, [swim]: privateEvent(), [codePath]: code(), ...documents });

/** The invite a phone sends right after scanning. */
const scanned = (uid, name, changes) => invite(uid, name, 'WAITING_LIST', { code: secret, invitedAt: serverTimestamp(), ...changes });
const scan = (uid, name, changes) => setDoc(doc(database.as(uid), `${swim}/invites/${uid}`), scanned(uid, name, changes));

describe('showing a private event’s code', () => {
  const show = (uid, changes, id = secret) => setDoc(doc(database.as(uid), `${swim}/codes/${id}`), newCode({ createdBy: uid, ...changes }));
  const givenEvent = changes => database.given({ ...people, [swim]: privateEvent(changes) });

  it('works for the owner and co-organizers', async () => {
    await givenEvent();
    await assertSucceeds(show('olga'));
    await assertSucceeds(show('omar', {}, 'ZxCvBnMaSdFgHjKlQwEr'));
  });

  it('is refused for everyone else, invited or in the draw', async () => {
    await givenEvent();
    await database.given({ [`${swim}/entries/ana`]: entry('ana', 'Ana') });
    await assertFails(show('ana'));
    await assertFails(show('ben'));
  });

  it('is refused for public and removed events', async () => {
    await givenEvent({ inviteOnly: false });
    await assertFails(show('olga'));
    await givenEvent({ removed: true });
    await assertFails(show('olga'));
  });

  it('is refused with a secret that could be guessed, another name or a made-up time', async () => {
    await givenEvent();
    await assertFails(show('olga', {}, '1234'));
    await assertFails(show('olga', { createdBy: 'omar' }));
    await assertFails(show('olga', { eventName: 'Free pizza' }));
    await assertFails(show('olga', { createdAt: fromNow(DAY) }));
    await assertFails(show('olga', { lastsForever: true }));
  });

  it('can’t give a code more time, or take one back', async () => {
    await given();
    await assertFails(setDoc(doc(database.as('olga'), codePath), newCode()));
    await assertFails(updateDoc(doc(database.as('olga'), codePath), { createdAt: serverTimestamp() }));
    await assertFails(deleteDoc(doc(database.as('olga'), codePath)));
  });
});

describe('reading a code', () => {
  it('takes its secret and stops after ten minutes', async () => {
    await given();
    await assertSucceeds(getDoc(doc(database.as('ana'), codePath)));
    await assertFails(getDoc(doc(database.signedOut(), codePath)));
    await given({ [codePath]: code({ createdAt: fromNow(-10 * MINUTE) }) });
    await assertFails(getDoc(doc(database.as('ana'), codePath)));
  });

  it('never shows a list of them', async () => {
    await given();
    await assertFails(getDocs(collection(database.as('ana'), `${swim}/codes`)));
    await assertFails(getDocs(collection(database.as('olga'), `${swim}/codes`)));
  });
});

describe('scanning a private event’s code', () => {
  it('gives an invite, and with it the event', async () => {
    await given();
    await assertFails(getDoc(doc(database.as('ana'), swim)));
    await assertSucceeds(scan('ana', 'Ana'));
    await assertSucceeds(getDoc(doc(database.as('ana'), swim)));
  });

  it('works just before ten minutes are over, and not after', async () => {
    await given({ [codePath]: code({ createdAt: fromNow(-10 * MINUTE + 15_000) }) });
    await assertSucceeds(scan('ana', 'Ana'));
    await given({ [codePath]: code({ createdAt: fromNow(-10 * MINUTE) }) });
    await assertFails(scan('ben', ''));
  });

  it('works for several people, and next to a newer code', async () => {
    await given({ [`${swim}/codes/ZxCvBnMaSdFgHjKlQwEr`]: code({ createdBy: 'omar', createdAt: fromNow(-1000) }) });
    await assertSucceeds(scan('ana', 'Ana'));
    await assertSucceeds(scan('ben', ''));
  });

  it('works without a profile, but not under another name', async () => {
    await given();
    await assertFails(scan('ben', 'Ben'));
    await assertSucceeds(scan('ben', ''));
    await assertFails(scan('ana', ''));
    await assertFails(scan('ana', 'Olga'));
  });

  it('needs the right secret for the right event', async () => {
    await given({ 'events/chess': privateEvent({ name: 'Chess' }) });
    await assertFails(scan('ana', 'Ana', { code: 'AAAAAAAAAAAAAAAAAAAA' }));
    await assertFails(scan('ana', 'Ana', { code: null }));
    await assertFails(scan('ana', 'Ana', { code: 7 }));
    await assertFails(setDoc(doc(database.as('ana'), 'events/chess/invites/ana'), scanned('ana', 'Ana', { eventId: 'chess' })));
  });

  it('can’t invite someone else, or ask for more than a place in the draw', async () => {
    await given();
    await assertFails(setDoc(doc(database.as('ana'), `${swim}/invites/ben`), scanned('ben', 'Ben')));
    await assertFails(scan('ana', 'Ana', { kind: 'CO_ORGANIZER' }));
    await assertFails(scan('ana', 'Ana', { status: 'ACCEPTED' }));
    await assertFails(scan('ana', 'Ana', { invitedBy: 'omar' }));
    await assertFails(scan('ana', 'Ana', { eventName: 'Free pizza' }));
    await assertFails(scan('ana', 'Ana', { invitedAt: fromNow(-DAY) }));
  });

  it('is refused once the event is public or removed, or its maker no longer helps', async () => {
    await given({ [swim]: privateEvent({ inviteOnly: false }) });
    await assertFails(scan('ana', 'Ana'));
    await given({ [swim]: privateEvent({ removed: true }) });
    await assertFails(scan('ana', 'Ana'));
    await given({ [codePath]: code({ createdBy: 'omar' }), [swim]: privateEvent({ organizerIds: ['olga'] }) });
    await assertFails(scan('ana', 'Ana', { invitedBy: 'omar' }));
  });

  it('is refused for its organizers and people already in the draw', async () => {
    await given({ 'users/omar': profile('Omar'), [`${swim}/entries/ana`]: entry('ana', 'Ana') });
    await assertFails(scan('omar', 'Omar'));
    await assertFails(scan('ana', 'Ana'));
  });

  it('works again for someone who said no', async () => {
    await given({ [`${swim}/invites/ana`]: invite('ana', 'Ana', 'WAITING_LIST', { status: 'DECLINED', answeredAt: fromNow(-MINUTE) }) });
    await assertSucceeds(scan('ana', 'Ana'));
  });
});

describe('joining with a scanned invite', () => {
  const join = () => {
    const phone = database.as('ana');
    return writeBatch(phone)
      .set(doc(phone, `${swim}/entries/ana`), joining('ana', 'Ana'))
      .update(doc(phone, `${swim}/invites/ana`), { status: 'ACCEPTED', answeredAt: serverTimestamp() })
      .update(doc(phone, swim), { waitingCount: increment(1) })
      .commit();
  };
  const givenScannedYesterday = changes => given({
    [swim]: privateEvent(changes),
    [codePath]: code({ createdAt: fromNow(-DAY) }),
    [`${swim}/invites/ana`]: invite('ana', 'Ana', 'WAITING_LIST', { code: secret }),
  });

  it('works long after the code ran out', async () => {
    await givenScannedYesterday();
    await assertSucceeds(join());
  });

  it('still needs open registration, room and a verified account', async () => {
    await givenScannedYesterday({ registrationClosesAt: fromNow(-MINUTE) });
    await assertFails(join());
    await givenScannedYesterday({ waitingListLimit: 5, waitingCount: 5 });
    await assertFails(join());
    await givenScannedYesterday({ verifiedOnly: true });
    await assertFails(join());
  });
});
