import { describe, it } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { Bytes, collection, collectionGroup, deleteDoc, doc, getDoc, getDocs, increment, query, serverTimestamp, setDoc, updateDoc, where, writeBatch } from 'firebase/firestore';
import { DAY, entry, fromNow, invite, openEvent, profile, startDatabase } from './setup.js';

const database = startDatabase('organizing');
const swim = 'events/swim';
const people = { 'users/olga': profile('Olga'), 'users/ana': profile('Ana'), 'users/ben': profile('Ben'), 'admins/amir': {} };
const given = documents => database.given({ ...people, ...documents });
const newEvent = changes => openEvent({ createdAt: serverTimestamp(), ...changes });

describe('creating an event', () => {
  it('works with everything filled in', async () => {
    await given({});
    await assertSucceeds(setDoc(doc(database.as('olga'), swim), newEvent()));
  });

  it('needs a name, a place and at least one spot', async () => {
    await given({});
    const event = doc(database.as('olga'), swim);
    await assertFails(setDoc(event, newEvent({ name: '' })));
    await assertFails(setDoc(event, newEvent({ place: '' })));
    await assertFails(setDoc(event, newEvent({ spots: 0 })));
  });

  it('needs registration to open, then close, then the event to start', async () => {
    await given({});
    const event = doc(database.as('olga'), swim);
    await assertFails(setDoc(event, newEvent({ registrationOpensAt: fromNow(2 * DAY) })));
    await assertFails(setDoc(event, newEvent({ registrationClosesAt: fromNow(11 * DAY) })));
  });

  it('can’t be done in someone else’s name', async () => {
    await given({});
    await assertFails(setDoc(doc(database.as('ana'), swim), newEvent()));
    await assertFails(setDoc(doc(database.as('olga'), swim), newEvent({ ownerName: 'City of Edmonton' })));
  });

  it('can’t have someone else as the owner', async () => {
    await given({});
    await assertFails(setDoc(doc(database.as('ana'), swim), newEvent({ ownerName: 'Ana', organizerIds: ['ana'] })));
  });

  it('can’t start with people already in it', async () => {
    await given({});
    await assertFails(setDoc(doc(database.as('olga'), swim), newEvent({ waitingCount: 500 })));
  });
});

describe('changing an event', () => {
  it('works for organizers and nobody else', async () => {
    await given({ [swim]: openEvent({ organizerIds: ['olga', 'omar'] }) });
    await assertSucceeds(updateDoc(doc(database.as('olga'), swim), { description: 'Bring a towel.' }));
    await assertSucceeds(updateDoc(doc(database.as('omar'), swim), { description: 'Bring goggles.' }));
    await assertFails(updateDoc(doc(database.as('ana'), swim), { description: 'Mine now.' }));
  });

  it('can’t drop below the spots already taken', async () => {
    await given({ [swim]: openEvent({ spots: 5, takenSpots: 3, drawnAt: fromNow(-DAY) }) });
    await assertFails(updateDoc(doc(database.as('olga'), swim), { spots: 2 }));
    await assertSucceeds(updateDoc(doc(database.as('olga'), swim), { spots: 3 }));
  });

  it('can’t hand the event to someone else', async () => {
    await given({ [swim]: openEvent() });
    await assertFails(updateDoc(doc(database.as('olga'), swim), { ownerId: 'ana' }));
  });

  it('can’t rewrite who created it or when', async () => {
    await given({ [swim]: openEvent() });
    await assertFails(updateDoc(doc(database.as('olga'), swim), { ownerName: 'Someone else' }));
    await assertFails(updateDoc(doc(database.as('olga'), swim), { createdAt: serverTimestamp() }));
  });

  it('follows the owner’s new name, and only theirs', async () => {
    await given({ [swim]: openEvent({ organizerIds: ['olga', 'omar'] }), 'users/omar': profile('Omar') });
    const rename = (uid, ownerName) => updateDoc(doc(database.as(uid), swim), { ownerName });
    await assertFails(rename('olga', 'Olga Petrova'));
    await assertFails(rename('omar', 'Omar'));
    await assertSucceeds(updateDoc(doc(database.as('olga'), 'users/olga'), { name: 'Olga Petrova' }));
    await assertSucceeds(rename('olga', 'Olga Petrova'));
  });

  it('can’t claim a poster that isn’t there, or a count below zero', async () => {
    await given({ [swim]: openEvent() });
    await assertFails(updateDoc(doc(database.as('olga'), swim), { hasPoster: true }));
    await assertFails(updateDoc(doc(database.as('olga'), swim), { waitingCount: -1 }));
  });

  it('lets the owner remove it, but not a co-organizer', async () => {
    await given({ [swim]: openEvent({ organizerIds: ['olga', 'omar'] }) });
    await assertFails(updateDoc(doc(database.as('omar'), swim), { removed: true }));
    await assertSucceeds(updateDoc(doc(database.as('olga'), swim), { removed: true }));
    await assertFails(updateDoc(doc(database.as('olga'), swim), { removed: false }));
  });

  it('never deletes it', async () => {
    await given({ [swim]: openEvent() });
    await assertFails(deleteDoc(doc(database.as('olga'), swim)));
    await assertFails(deleteDoc(doc(database.as('amir'), swim)));
  });
});

describe('co-organizers', () => {
  it('take their name out of the draw when they are added', async () => {
    await given({ [swim]: openEvent({ waitingCount: 1 }), [`${swim}/entries/ana`]: entry('ana', 'Ana') });
    const phone = database.as('olga');
    await assertFails(updateDoc(doc(phone, swim), { organizerIds: ['olga', 'ana'] }));
    await assertSucceeds(writeBatch(phone)
      .update(doc(phone, swim), { organizerIds: ['olga', 'ana'], waitingCount: increment(-1) })
      .delete(doc(phone, `${swim}/entries/ana`))
      .commit());
  });

  it('can accept an invite themselves', async () => {
    await given({ [swim]: openEvent(), [`${swim}/invites/ana`]: invite('ana', 'Ana', 'CO_ORGANIZER') });
    const phone = database.as('ana');
    await assertSucceeds(writeBatch(phone)
      .update(doc(phone, swim), { organizerIds: ['olga', 'ana'] })
      .update(doc(phone, `${swim}/invites/ana`), { status: 'ACCEPTED', answeredAt: serverTimestamp() })
      .commit());
  });

  it('leave the draw when they accept, and their place is counted as free', async () => {
    const accept = counts => {
      const phone = database.as('ana');
      return writeBatch(phone)
        .update(doc(phone, swim), { organizerIds: ['olga', 'ana'], ...counts })
        .delete(doc(phone, `${swim}/entries/ana`))
        .update(doc(phone, `${swim}/invites/ana`), { status: 'ACCEPTED', answeredAt: serverTimestamp() })
        .commit();
    };
    const givenAna = changes => given({
      [swim]: openEvent({ waitingCount: 4, takenSpots: 1 }),
      [`${swim}/entries/ana`]: entry('ana', 'Ana', changes),
      [`${swim}/invites/ana`]: invite('ana', 'Ana', 'CO_ORGANIZER'),
    });
    await givenAna({ status: 'WAITING' });
    await assertFails(accept({}));
    await assertFails(accept({ waitingCount: 2 }));
    await assertFails(accept({ waitingCount: 3, takenSpots: 0 }));
    await assertSucceeds(accept({ waitingCount: 3 }));
    await givenAna({ status: 'SELECTED', selectedAt: fromNow(-DAY) });
    await assertFails(accept({ waitingCount: 3 }));
    await assertSucceeds(accept({ takenSpots: 0 }));
    await givenAna({ status: 'CANCELLED', cancelledBy: 'ENTRANT' });
    await assertFails(accept({ takenSpots: 0 }));
    await assertSucceeds(accept({}));
  });

  it('can’t change the counts when they weren’t in the draw', async () => {
    await given({ [swim]: openEvent({ waitingCount: 4 }), [`${swim}/invites/ana`]: invite('ana', 'Ana', 'CO_ORGANIZER') });
    const phone = database.as('ana');
    await assertFails(writeBatch(phone)
      .update(doc(phone, swim), { organizerIds: ['olga', 'ana'], waitingCount: 3 })
      .update(doc(phone, `${swim}/invites/ana`), { status: 'ACCEPTED', answeredAt: serverTimestamp() })
      .commit());
  });

  it('can take back a no, but not a yes, and only their own', async () => {
    const takeBack = (uid, changes = {}) =>
      updateDoc(doc(database.as(uid), `${swim}/invites/ana`), { status: 'PENDING', answeredAt: null, ...changes });
    const givenAnswer = status => given({
      [swim]: openEvent(),
      [`${swim}/invites/ana`]: invite('ana', 'Ana', 'CO_ORGANIZER', { status, answeredAt: fromNow(-DAY) }),
    });
    await givenAnswer('ACCEPTED');
    await assertFails(takeBack('ana'));
    await givenAnswer('DECLINED');
    await assertFails(takeBack('ben'));
    await assertFails(takeBack('ana', { answeredAt: serverTimestamp() }));
    await assertFails(takeBack('ana', { kind: 'WAITING_LIST' }));
    await assertFails(takeBack('ana', { status: 'ACCEPTED' }));
    await assertSucceeds(takeBack('ana'));
  });

  it('can’t bend an invite', async () => {
    const accept = (organizerIds, status = 'ACCEPTED') => {
      const phone = database.as('ana');
      return writeBatch(phone)
        .update(doc(phone, swim), { organizerIds })
        .update(doc(phone, `${swim}/invites/ana`), { status, answeredAt: serverTimestamp() })
        .commit();
    };
    await given({ [swim]: openEvent(), [`${swim}/invites/ana`]: invite('ana', 'Ana', 'CO_ORGANIZER') });
    await assertFails(accept(['ana']));
    await assertFails(accept(['olga', 'ana', 'ben']));
    await assertFails(accept(['olga', 'ben']));
    await assertFails(accept(['olga', 'ana'], 'DECLINED'));
    await assertFails(updateDoc(doc(database.as('ana'), swim), { organizerIds: ['olga', 'ana'] }));
    await assertFails(updateDoc(doc(database.as('ana'), `${swim}/invites/ana`), { status: 'ACCEPTED', answeredAt: serverTimestamp() }));
  });

  it('can’t use another kind of invite, an old one, or stay in the draw', async () => {
    const add = () => updateDoc(doc(database.as('ana'), swim), { organizerIds: ['olga', 'ana'] });
    await given({ [swim]: openEvent({ inviteOnly: true }), [`${swim}/invites/ana`]: invite('ana', 'Ana', 'WAITING_LIST', { status: 'ACCEPTED' }) });
    await assertFails(add());
    await database.given({ [`${swim}/invites/ana`]: invite('ana', 'Ana', 'CO_ORGANIZER', { status: 'ACCEPTED' }) });
    await assertFails(add());
    await database.given({ [`${swim}/invites/ana`]: invite('ana', 'Ana', 'CO_ORGANIZER'), [`${swim}/entries/ana`]: entry('ana', 'Ana') });
    const phone = database.as('ana');
    await assertFails(writeBatch(phone)
      .update(doc(phone, swim), { organizerIds: ['olga', 'ana'] })
      .update(doc(phone, `${swim}/invites/ana`), { status: 'ACCEPTED', answeredAt: serverTimestamp() })
      .commit());
  });

  it('can’t be swapped for someone else', async () => {
    await given({ [swim]: openEvent({ organizerIds: ['olga', 'omar', 'ana'] }) });
    await assertFails(updateDoc(doc(database.as('olga'), swim), { organizerIds: ['olga', 'ben'] }));
  });

  it('can stop helping, but the owner can’t leave', async () => {
    await given({ [swim]: openEvent({ organizerIds: ['olga', 'omar', 'ana'] }) });
    const organizers = (uid, organizerIds) => updateDoc(doc(database.as(uid), swim), { organizerIds });
    await assertFails(organizers('omar', ['olga']));
    await assertFails(organizers('omar', ['olga', 'omar']));
    await assertFails(organizers('olga', ['omar', 'ana']));
    await assertFails(organizers('ben', ['olga', 'omar', 'ana']));
    await assertSucceeds(organizers('omar', ['olga', 'ana']));
  });

  it('are added one at a time, at the end, and only once', async () => {
    await given({ [swim]: openEvent({ organizerIds: ['olga', 'omar'] }) });
    const change = organizerIds => updateDoc(doc(database.as('olga'), swim), { organizerIds });
    await assertFails(change(['olga', 'omar', 'ana', 'ben']));
    await assertFails(change(['olga', 'ben', 'ana']));
    await assertFails(change(['olga', 'omar', 'omar']));
    await assertSucceeds(change(['olga', 'omar', 'ana']));
  });

  it('can’t add themselves without an invite', async () => {
    await given({ [swim]: openEvent() });
    await assertFails(updateDoc(doc(database.as('ana'), swim), { organizerIds: ['olga', 'ana'] }));
  });

  it('can’t add more co-organizers or push out the owner', async () => {
    await given({ [swim]: openEvent({ organizerIds: ['olga', 'omar'] }) });
    await assertFails(updateDoc(doc(database.as('omar'), swim), { organizerIds: ['olga', 'omar', 'ana'] }));
    await assertFails(updateDoc(doc(database.as('omar'), swim), { organizerIds: ['omar'] }));
    await assertSucceeds(updateDoc(doc(database.as('olga'), swim), { organizerIds: ['olga'] }));
  });
});

describe('inviting people', () => {
  const newInvite = (kind, changes) => invite('ana', 'Ana', kind, { invitedAt: serverTimestamp(), ...changes });

  it('to the waiting list only works for invite-only events', async () => {
    await given({ [swim]: openEvent() });
    await assertFails(setDoc(doc(database.as('olga'), `${swim}/invites/ana`), newInvite('WAITING_LIST')));
    await database.given({ [swim]: openEvent({ inviteOnly: true }) });
    await assertSucceeds(setDoc(doc(database.as('olga'), `${swim}/invites/ana`), newInvite('WAITING_LIST')));
  });

  it('to be a co-organizer is up to the owner', async () => {
    await given({ [swim]: openEvent({ organizerIds: ['olga', 'omar'] }) });
    await assertFails(setDoc(doc(database.as('omar'), `${swim}/invites/ana`), newInvite('CO_ORGANIZER', { invitedBy: 'omar' })));
    await assertSucceeds(setDoc(doc(database.as('olga'), `${swim}/invites/ana`), newInvite('CO_ORGANIZER')));
  });

  it('can’t be done for a co-organizer, or once the event was removed', async () => {
    await given({ [swim]: openEvent({ inviteOnly: true, organizerIds: ['olga', 'ana'] }) });
    await assertFails(setDoc(doc(database.as('olga'), `${swim}/invites/ana`), newInvite('WAITING_LIST')));
    await database.given({ [swim]: openEvent({ inviteOnly: true, removed: true }) });
    await assertFails(setDoc(doc(database.as('olga'), `${swim}/invites/ana`), newInvite('WAITING_LIST')));
  });

  it('can’t be done by someone who isn’t an organizer', async () => {
    await given({ [swim]: openEvent({ inviteOnly: true }) });
    await assertFails(setDoc(doc(database.as('ana'), `${swim}/invites/ana`), newInvite('WAITING_LIST', { invitedBy: 'ana' })));
  });
});

describe('posters', () => {
  const poster = changes => ({
    eventId: 'swim', image: Bytes.fromUint8Array(new Uint8Array(1000)), zoom: 1, x: 0, y: 0,
    background: '#E8502A', corners: false, updatedAt: serverTimestamp(), ...changes,
  });
  const savePoster = (uid, changes) => {
    const phone = database.as(uid);
    return writeBatch(phone).set(doc(phone, 'posters/swim'), poster(changes)).update(doc(phone, swim), { hasPoster: true }).commit();
  };

  it('can be added and replaced by an organizer only', async () => {
    await given({ [swim]: openEvent() });
    await assertFails(savePoster('ana'));
    await assertSucceeds(savePoster('olga'));
    await assertSucceeds(savePoster('olga', { zoom: 2 }));
  });

  it('can’t be swapped by someone else, or saved without telling the event', async () => {
    await given({ [swim]: openEvent({ hasPoster: true }), 'posters/swim': poster({ updatedAt: fromNow(-DAY) }) });
    await assertFails(setDoc(doc(database.as('ana'), 'posters/swim'), poster()));
    await database.given({ [swim]: openEvent() });
    await assertFails(setDoc(doc(database.as('olga'), 'posters/swim'), poster()));
  });

  it('can be saved together with a new event', async () => {
    await given({});
    const phone = database.as('olga');
    await assertSucceeds(writeBatch(phone)
      .set(doc(phone, swim), newEvent({ hasPoster: true }))
      .set(doc(phone, 'posters/swim'), poster())
      .commit());
  });

  it('can’t be too big', async () => {
    await given({ [swim]: openEvent() });
    await assertFails(savePoster('olga', { image: Bytes.fromUint8Array(new Uint8Array(700 * 1024 + 1)) }));
  });

  it('can be browsed and removed by an admin', async () => {
    await given({ [swim]: openEvent({ hasPoster: true }), 'posters/swim': poster({ updatedAt: fromNow(-DAY) }) });
    const phone = database.as('amir');
    await assertSucceeds(getDocs(collection(phone, 'posters')));
    await assertFails(getDocs(collection(database.as('ana'), 'posters')));
    await assertSucceeds(writeBatch(phone).delete(doc(phone, 'posters/swim')).update(doc(phone, swim), { hasPoster: false }).commit());
  });

  it('of an invite-only event stay hidden', async () => {
    await given({ [swim]: openEvent({ hasPoster: true, inviteOnly: true }), 'posters/swim': poster({ updatedAt: fromNow(-DAY) }) });
    await assertFails(getDoc(doc(database.as('ana'), 'posters/swim')));
    await assertSucceeds(getDoc(doc(database.as('olga'), 'posters/swim')));
  });
});

describe('comments', () => {
  const comment = (uid, name, changes) => ({ authorId: uid, authorName: name, text: 'Is parking free?', byOrganizer: false, createdAt: serverTimestamp(), ...changes });

  it('can be posted and read by anyone who sees the event', async () => {
    await given({ [swim]: openEvent() });
    await assertSucceeds(setDoc(doc(database.as('ana'), `${swim}/comments/one`), comment('ana', 'Ana')));
    await assertSucceeds(getDocs(collection(database.as('ben'), `${swim}/comments`)));
  });

  it('can’t be empty, or posted as someone else', async () => {
    await given({ [swim]: openEvent() });
    const one = doc(database.as('ana'), `${swim}/comments/one`);
    await assertFails(setDoc(one, comment('ana', 'Ana', { text: '' })));
    await assertFails(setDoc(one, comment('ben', 'Ben')));
    await assertFails(setDoc(one, comment('ana', 'Ana', { byOrganizer: true })));
  });

  it('close when the event is removed', async () => {
    await given({ [swim]: openEvent({ removed: true }) });
    await assertFails(setDoc(doc(database.as('olga'), `${swim}/comments/one`), comment('olga', 'Olga', { byOrganizer: true })));
  });

  it('can be deleted by their author, an organizer or an admin', async () => {
    const saved = comment('ana', 'Ana', { createdAt: fromNow(-DAY) });
    await given({ [swim]: openEvent(), [`${swim}/comments/one`]: saved, [`${swim}/comments/two`]: saved, [`${swim}/comments/three`]: saved });
    await assertFails(deleteDoc(doc(database.as('ben'), `${swim}/comments/one`)));
    await assertSucceeds(deleteDoc(doc(database.as('ana'), `${swim}/comments/one`)));
    await assertSucceeds(deleteDoc(doc(database.as('olga'), `${swim}/comments/two`)));
    await assertSucceeds(deleteDoc(doc(database.as('amir'), `${swim}/comments/three`)));
  });

  it('can be reviewed across events by an admin', async () => {
    await given({ [swim]: openEvent() });
    await assertSucceeds(getDocs(collectionGroup(database.as('amir'), 'comments')));
    await assertFails(getDocs(collectionGroup(database.as('ana'), 'comments')));
  });
});

describe('alerts', () => {
  const log = changes => ({
    eventId: 'swim', eventName: 'Learn to swim', senderId: 'olga', senderName: 'Olga', kind: 'MESSAGE',
    audience: 'WAITING', text: 'Bring a towel.', recipients: 1, sentAt: serverTimestamp(), ...changes,
  });
  const alert = changes => ({
    kind: 'MESSAGE', eventId: 'swim', eventName: 'Learn to swim', text: 'Bring a towel.', logId: 'one',
    sentAt: serverTimestamp(), readAt: null, ...changes,
  });
  const send = (uid, recipients, logChanges, alertChanges) => {
    const phone = database.as(uid);
    const batch = writeBatch(phone).set(doc(phone, 'alertLog/one'), log(logChanges));
    recipients.forEach(person => batch.set(doc(phone, `users/${person}/alerts/one`), alert(alertChanges)));
    return batch.commit();
  };
  const givenAnaWaiting = () => given({ [swim]: openEvent({ waitingCount: 1 }), [`${swim}/entries/ana`]: entry('ana', 'Ana') });

  it('reach people in the event, and are logged', async () => {
    await givenAnaWaiting();
    await assertSucceeds(send('olga', ['ana']));
    await assertSucceeds(getDocs(collection(database.as('ana'), 'users/ana/alerts')));
    await assertSucceeds(getDocs(collection(database.as('amir'), 'alertLog')));
  });

  it('can’t reach people who have nothing to do with the event', async () => {
    await givenAnaWaiting();
    await assertFails(send('olga', ['ben']));
  });

  it('can’t be sent by anyone but an organizer', async () => {
    await givenAnaWaiting();
    await assertFails(send('ben', ['ana'], { senderId: 'ben', senderName: 'Ben' }));
  });

  it('can’t be sent without a log, or say something else than the log', async () => {
    await givenAnaWaiting();
    await assertFails(setDoc(doc(database.as('olga'), 'users/ana/alerts/one'), alert()));
    await assertFails(send('olga', ['ana'], {}, { text: 'Send me money.' }));
  });

  it('can’t borrow another organizer’s log line, or one from another event', async () => {
    await given({
      [swim]: openEvent({ waitingCount: 1, organizerIds: ['olga', 'omar'] }),
      [`${swim}/entries/ana`]: entry('ana', 'Ana'),
      'alertLog/one': log({ senderId: 'omar', sentAt: fromNow(-DAY) }),
      'alertLog/two': log({ eventId: 'chess', sentAt: fromNow(-DAY) }),
    });
    const phone = database.as('olga');
    await assertFails(setDoc(doc(phone, 'users/ana/alerts/one'), alert()));
    await assertFails(setDoc(doc(phone, 'users/ana/alerts/two'), alert({ logId: 'two' })));
  });

  it('go to fifteen people in one save', async () => {
    const names = Array.from({ length: 15 }, (_, index) => `person${index}`);
    const entries = Object.fromEntries(names.map(name => [`${swim}/entries/${name}`, entry(name, name)]));
    await given({ [swim]: openEvent({ waitingCount: 15 }), ...entries });
    await assertSucceeds(send('olga', names, { recipients: 15 }));
  });

  it('can be marked as read by the person who got them, and nothing else', async () => {
    await given({ 'users/ana/alerts/one': alert({ sentAt: fromNow(-DAY) }) });
    const mine = doc(database.as('ana'), 'users/ana/alerts/one');
    await assertSucceeds(updateDoc(mine, { readAt: serverTimestamp() }));
    await assertFails(updateDoc(mine, { readAt: serverTimestamp(), text: 'Changed' }));
    await assertFails(updateDoc(mine, { readAt: fromNow(DAY) }));
    await assertFails(getDoc(doc(database.as('ben'), 'users/ana/alerts/one')));
  });

  it('stay in the log for good', async () => {
    await given({ 'alertLog/one': log({ sentAt: fromNow(-DAY) }) });
    await assertFails(deleteDoc(doc(database.as('olga'), 'alertLog/one')));
    await assertFails(updateDoc(doc(database.as('amir'), 'alertLog/one'), { text: 'Changed' }));
    await assertFails(getDocs(collection(database.as('ana'), 'alertLog')));
  });
});

describe('admins', () => {
  it('can take down an event but not rewrite it', async () => {
    await given({ [swim]: openEvent() });
    await assertFails(updateDoc(doc(database.as('amir'), swim), { name: 'Changed' }));
    await assertSucceeds(updateDoc(doc(database.as('amir'), swim), { removed: true }));
  });

  it('can only take things away, never put them back', async () => {
    await given({ [swim]: openEvent({ removed: true, waitingCount: 1, takenSpots: 1 }) });
    const change = changes => updateDoc(doc(database.as('amir'), swim), changes);
    await assertFails(change({ removed: false }));
    await assertFails(change({ hasPoster: true }));
    await assertFails(change({ waitingCount: 2 }));
    await assertFails(change({ waitingCount: -1 }));
    await assertFails(change({ takenSpots: 2 }));
    await assertFails(change({ takenSpots: -1 }));
  });

  it('can take away a co-organizer, but not the owner, and can’t add anyone', async () => {
    await given({ [swim]: openEvent({ organizerIds: ['olga', 'omar'] }) });
    const organizers = organizerIds => updateDoc(doc(database.as('amir'), swim), { organizerIds });
    await assertFails(organizers(['omar']));
    await assertFails(organizers(['olga', 'omar', 'amir']));
    await assertFails(organizers(['olga', 'amir']));
    await assertSucceeds(organizers(['olga']));
  });

  it('can see every event', async () => {
    await given({ [swim]: openEvent({ inviteOnly: true }) });
    await assertSucceeds(getDocs(collection(database.as('amir'), 'events')));
  });

  it('can take a removed person out of a draw', async () => {
    await given({ [swim]: openEvent({ waitingCount: 1 }), [`${swim}/entries/ana`]: entry('ana', 'Ana') });
    const phone = database.as('amir');
    await assertSucceeds(writeBatch(phone).delete(doc(phone, `${swim}/entries/ana`)).update(doc(phone, swim), { waitingCount: increment(-1) }).commit());
  });

  it('can also organize and join like everyone else', async () => {
    await given({ 'users/amir': profile('Amir') });
    await assertSucceeds(setDoc(doc(database.as('amir'), swim), newEvent({ ownerId: 'amir', ownerName: 'Amir', organizerIds: ['amir'] })));
  });
});

describe('my organized events', () => {
  it('can be listed by the organizer', async () => {
    await given({ [swim]: openEvent({ inviteOnly: true }) });
    const mine = uid => getDocs(query(collection(database.as(uid), 'events'), where('organizerIds', 'array-contains', uid)));
    await assertSucceeds(mine('olga'));
  });
});
