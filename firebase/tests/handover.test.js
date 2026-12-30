import { describe, it } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { deleteDoc, doc, getDoc, serverTimestamp, setDoc, updateDoc, writeBatch } from 'firebase/firestore';
import { DAY, entry, fromNow, invite, openEvent, profile, startDatabase } from './setup.js';

// Olga owns the swimming lessons, and Omar, Ana and Ben help. She asks them in that order to take over, and each
// of them gets 24 hours to answer.

const database = startDatabase('handover');
const swim = 'events/swim';
const handoverPath = 'handovers/swim';
const HOUR = DAY / 24;
const MINUTE = HOUR / 60;

const everyone = ['olga', 'omar', 'ana', 'ben'];
const event = changes => openEvent({ organizerIds: everyone, ...changes });
const people = {
  'users/olga': profile('Olga'), 'users/omar': profile('Omar'), 'users/ana': profile('Ana'), 'users/ben': profile('Ben'),
};
const askText = 'Olga is asking you to take over Learn to swim.';
const refusedText = 'Nobody could take over Learn to swim.';
const handover = changes => ({
  people: ['omar', 'ana', 'ben'], answerHours: 24, turn: 0, turnStartedAt: fromNow(-HOUR), askText, refusedText, logId: 'one', ...changes,
});
const log = changes => ({
  eventId: 'swim', eventName: 'Learn to swim', senderId: 'olga', senderName: 'Olga', kind: 'HANDOVER',
  audience: 'CO_ORGANIZERS', text: askText, recipients: 3, sentAt: fromNow(-HOUR), ...changes,
});
const given = documents => database.given({ ...people, [swim]: event(), 'alertLog/one': log(), ...documents });
/** The handover, with the first person asked this many hours ago. */
const askedAgo = (hours, changes) => given({ [handoverPath]: handover({ turnStartedAt: fromNow(-hours * HOUR), ...changes }) });
/** An event whose owner deleted their profile while others are asked. */
const withoutOwner = changes => event({ organizerIds: ['omar', 'ana', 'ben'], ...changes });

const name = uid => uid[0].toUpperCase() + uid.slice(1);
const accept = (uid, changes = {}, organizers = everyone) => {
  const as = database.as(uid);
  return writeBatch(as)
    .update(doc(as, swim), { ownerId: uid, ownerName: name(uid), organizerIds: [uid, ...organizers.filter(it => it !== uid)], ...changes })
    .delete(doc(as, handoverPath))
    .commit();
};
const sayNo = (uid, turn, changes) =>
  updateDoc(doc(database.as(uid), handoverPath), { turn, turnStartedAt: serverTimestamp(), ...changes });

describe('starting a handover', () => {
  let lines = 0;
  const start = (changes, uid = 'olga', logChanges) => {
    const as = database.as(uid);
    const logId = `line${++lines}`;
    return writeBatch(as)
      .set(doc(as, `alertLog/${logId}`), log({ senderId: uid, senderName: name(uid), sentAt: serverTimestamp(), ...logChanges }))
      .set(doc(as, handoverPath), handover({ turnStartedAt: serverTimestamp(), logId, ...changes }))
      .commit();
  };

  it('works for the owner, with one to three co-organizers', async () => {
    for (const some of [['ben'], ['ben', 'omar'], ['ben', 'omar', 'ana']]) {
      await given({});
      await assertSucceeds(start({ people: some }));
    }
  });

  it('isn’t for co-organizers or anyone else', async () => {
    await given({});
    await assertFails(start({ people: ['ana'] }, 'omar'));
    await assertFails(start({ people: ['omar'] }, 'eve'));
  });

  it('only asks co-organizers, each of them once', async () => {
    await given({ [swim]: event({ organizerIds: [...everyone, 'dan'] }) });
    await assertFails(start({ people: [] }));
    await assertFails(start({ people: ['eve'] }));
    await assertFails(start({ people: ['olga'] }));
    await assertFails(start({ people: ['omar', 'omar'] }));
    await assertFails(start({ people: ['omar', 'ana', 'ben', 'dan'] }));
  });

  it('gives everyone at least an hour', async () => {
    await given({});
    await assertFails(start({ answerHours: 0 }));
    await assertFails(start({ answerHours: 0.5 }));
    await assertFails(start({ answerHours: 1.5 }));
    await assertSucceeds(start({ answerHours: 1 }));
  });

  it('has to fit before the event starts', async () => {
    await given({ [swim]: event({ startsAt: fromNow(6 * HOUR + MINUTE) }) });
    await assertFails(start({ answerHours: 3 }));
    await assertSucceeds(start({ answerHours: 2 }));
    await assertSucceeds(start({ people: ['omar', 'ana'], answerHours: 3 }));
    await given({ [swim]: event({ startsAt: fromNow(6 * HOUR - MINUTE) }) });
    await assertFails(start({ answerHours: 2 }));
  });

  it('has to fit before the next time of a weekly event', async () => {
    // It started nine days ago, so the next one is in five days.
    const startsAt = fromNow(-9 * DAY + MINUTE);
    await given({ [swim]: event({ startsAt, repeatsWeekly: true }) });
    await assertFails(start({ answerHours: 41 }));
    await assertSucceeds(start({ answerHours: 40 }));
    await given({ [swim]: event({ startsAt, repeatsWeekly: false }) });
    await assertFails(start({ answerHours: 1 }));
  });

  it('starts from the beginning, right now', async () => {
    await given({});
    await assertFails(start({ turn: 1 }));
    await assertFails(start({ turnStartedAt: fromNow(-DAY) }));
    await assertFails(start({ turnStartedAt: fromNow(DAY) }));
  });

  it('needs its line in the log', async () => {
    await given({});
    await assertFails(start({}, 'olga', { text: 'Something else' }));
    await assertFails(start({}, 'olga', { kind: 'MESSAGE' }));
    await given({ 'events/chess': event() });
    await assertFails(start({}, 'olga', { eventId: 'chess' }));
    await given({ 'alertLog/omars': log({ senderId: 'omar' }) });
    await assertFails(start({ logId: 'omars' }));
    await assertFails(start({ logId: 'none' }));
  });

  it('has nothing else in it, and says something', async () => {
    await given({});
    await assertFails(start({ owner: 'olga' }));
    await assertFails(start({ people: 'omar' }));
    await assertFails(start({ refusedText: '' }));
    await assertFails(start({ refusedText: 'a'.repeat(501) }));
    const { refusedText: _, ...incomplete } = handover({ turnStartedAt: serverTimestamp() });
    await assertFails(setDoc(doc(database.as('olga'), handoverPath), incomplete));
  });

  it('doesn’t work for an event that was removed', async () => {
    await given({ [swim]: event({ removed: true }) });
    await assertFails(start({}));
  });

  it('can be started again, and cancelled, but only by the owner', async () => {
    await askedAgo(1);
    await assertFails(deleteDoc(doc(database.as('omar'), handoverPath)));
    await assertFails(deleteDoc(doc(database.as('ana'), handoverPath)));
    await assertSucceeds(start({ people: ['ben'] }));
    await assertSucceeds(deleteDoc(doc(database.as('olga'), handoverPath)));
  });
});

describe('whose turn it is', () => {
  const canSee = uid => assertSucceeds(getDoc(doc(database.as(uid), handoverPath)));
  const cannotSee = uid => assertFails(getDoc(doc(database.as(uid), handoverPath)));
  /** Only this person can see it, say no and take over. */
  const isTurnOf = async (uid, turn, organizers) => {
    for (const other of ['omar', 'ana', 'ben'].filter(it => it !== uid)) {
      await cannotSee(other);
      await assertFails(accept(other, {}, organizers));
    }
    await assertFails(sayNo(uid, turn + 1 > 3 ? 1 : turn + 1));
    await canSee(uid);
    await canSee('olga');
    await assertSucceeds(accept(uid, {}, organizers));
  };

  it('begins with the first one', async () => {
    await askedAgo(0);
    await isTurnOf('omar', 1);
  });

  it('is still theirs a minute before their time is up', async () => {
    await askedAgo(24 - 1 / 60);
    await isTurnOf('omar', 1);
  });

  it('goes to the next one when time runs out', async () => {
    await askedAgo(24 + 1 / 60);
    await isTurnOf('ana', 2);
  });

  it('goes on to the last one', async () => {
    await askedAgo(48 + 1 / 60);
    await isTurnOf('ben', 3);
  });

  it('is nobody’s after the last one, and then every organizer can see how it ended', async () => {
    await askedAgo(72 + 1 / 60);
    for (const uid of ['omar', 'ana', 'ben']) {
      await canSee(uid);
      await assertFails(accept(uid));
      await assertFails(sayNo(uid, 3));
    }
    await cannotSee('eve');
  });

  it('counts from the last no', async () => {
    await askedAgo(23, { turn: 1 });
    await isTurnOf('ana', 2);
  });

  it('skips someone who isn’t a co-organizer anymore', async () => {
    const left = ['olga', 'ana', 'ben'];
    await given({ [swim]: event({ organizerIds: left }), [handoverPath]: handover() });
    await isTurnOf('ana', 2, left);
  });

  it('gives nobody less time because someone else was skipped', async () => {
    const left = ['olga', 'ana', 'ben'];
    await given({ [swim]: event({ organizerIds: left }), [handoverPath]: handover({ turnStartedAt: fromNow(-47 * HOUR) }) });
    await isTurnOf('ana', 2, left);
  });

  it('stops when the event starts, also after its date was moved', async () => {
    await given({ [swim]: event({ registrationClosesAt: fromNow(-HOUR), startsAt: fromNow(-MINUTE) }), [handoverPath]: handover() });
    await assertFails(accept('omar'));
    await assertFails(sayNo('omar', 1));
    await assertSucceeds(deleteDoc(doc(database.as('ana'), handoverPath)));
  });

  it('stops at the next time of a weekly event, and not a week later again', async () => {
    // It took place eight days ago and yesterday.
    const weekly = event({ startsAt: fromNow(-8 * DAY), repeatsWeekly: true });
    const askedHoursAgo = hours => ({ [swim]: weekly, [handoverPath]: handover({ turnStartedAt: fromNow(-hours * HOUR), answerHours: 48 }) });
    await given(askedHoursAgo(25));
    await assertFails(accept('omar'));
    await assertSucceeds(deleteDoc(doc(database.as('ana'), handoverPath)));
    await given(askedHoursAgo(23));
    await assertFails(deleteDoc(doc(database.as('ana'), handoverPath)));
    await assertSucceeds(accept('omar'));
  });

  it('stops when the event was removed', async () => {
    await given({ [swim]: event({ removed: true }), [handoverPath]: handover() });
    await assertFails(accept('omar'));
  });

  it('looks the same to the others as no handover at all', async () => {
    await given({});
    await cannotSee('omar');
    await cannotSee('eve');
    await canSee('olga');
  });
});

describe('saying no', () => {
  it('passes it on right away, with the whole time for the next one', async () => {
    await askedAgo(1);
    await assertFails(sayNo('omar', 0));
    await assertFails(sayNo('omar', 2));
    await assertFails(sayNo('omar', 1, { turnStartedAt: fromNow(-DAY) }));
    await assertFails(sayNo('omar', 1, { answerHours: 1 }));
    await assertFails(sayNo('omar', 1, { people: ['omar', 'ben'] }));
    await assertFails(sayNo('olga', 1));
    await assertSucceeds(sayNo('omar', 1));
    await assertFails(accept('omar'));
    await assertSucceeds(accept('ana'));
  });

  it('also moves past the ones whose time ran out', async () => {
    await askedAgo(30);
    await assertFails(sayNo('ana', 1));
    await assertSucceeds(sayNo('ana', 2));
  });
});

describe('taking over', () => {
  it('makes them the owner, first in the list, and keeps everyone else', async () => {
    await askedAgo(1);
    await assertFails(accept('omar', { ownerName: 'Olga' }));
    await assertFails(accept('omar', { organizerIds: ['omar', 'ana', 'ben'] }));
    await assertFails(accept('omar', { organizerIds: everyone }));
    await assertFails(accept('omar', { ownerId: 'ana', ownerName: 'Ana' }));
    await assertFails(accept('omar', { ownerId: 'ana' }));
    await assertFails(accept('omar', { spots: 500 }));
    await assertSucceeds(accept('omar'));
  });

  it('ends the handover', async () => {
    await askedAgo(1);
    await assertFails(updateDoc(doc(database.as('omar'), swim), { ownerId: 'omar', ownerName: 'Omar', organizerIds: ['omar', 'olga', 'ana', 'ben'] }));
  });

  it('isn’t possible without being asked', async () => {
    await given({});
    await assertFails(accept('omar'));
  });

  it('leaves the old owner as a co-organizer with an invite, who can stop helping', async () => {
    await askedAgo(1);
    const as = database.as('omar');
    const takeOver = changes => writeBatch(as)
      .update(doc(as, swim), { ownerId: 'omar', ownerName: 'Omar', organizerIds: ['omar', 'olga', 'ana', 'ben'] })
      .delete(doc(as, handoverPath))
      .set(doc(as, `${swim}/invites/olga`), invite('olga', 'Olga', 'CO_ORGANIZER', {
        status: 'ACCEPTED', invitedBy: 'omar', invitedAt: serverTimestamp(), answeredAt: serverTimestamp(), ...changes,
      }))
      .commit();
    await assertFails(takeOver({ name: 'Eve' }));
    await assertFails(takeOver({ kind: 'WAITING_LIST' }));
    await assertFails(takeOver({ status: 'PENDING', answeredAt: null }));
    await assertFails(takeOver({ invitedBy: 'olga' }));
    for (const wrong of [
      { status: 'DECLINED' }, { userId: 'ana' }, { eventId: 'chess' }, { eventName: 'Chess' }, { code: 'a'.repeat(20) },
      { invitedAt: fromNow(-DAY) }, { answeredAt: fromNow(-DAY) }, { answeredAt: null }, { note: 'Hi' },
    ]) await assertFails(takeOver(wrong));
    await assertSucceeds(takeOver({}));
    await assertFails(updateDoc(doc(database.as('omar'), swim), { organizerIds: ['olga', 'ana', 'ben'] }));
    await assertSucceeds(updateDoc(doc(database.as('olga'), swim), { organizerIds: ['omar', 'ana', 'ben'] }));
  });

  it('can’t be used to give someone an accepted invite otherwise', async () => {
    await given({});
    const accepted = invite('omar', 'Omar', 'CO_ORGANIZER', { status: 'ACCEPTED', invitedAt: serverTimestamp(), answeredAt: serverTimestamp() });
    await assertFails(setDoc(doc(database.as('olga'), `${swim}/invites/omar`), accepted));
    const olgas = { ...accepted, userId: 'olga', name: 'Olga' };
    await assertFails(setDoc(doc(database.as('omar'), `${swim}/invites/olga`), { ...olgas, invitedBy: 'omar' }));
    await assertFails(setDoc(doc(database.as('olga'), `${swim}/invites/olga`), olgas));
  });
});

describe('the alerts about a handover', () => {
  const alert = changes => ({
    kind: 'HANDOVER', eventId: 'swim', eventName: 'Learn to swim', text: askText, logId: 'one', sentAt: serverTimestamp(), readAt: null, ...changes,
  });
  const tell = (from, to, changes, id = 'one') => setDoc(doc(database.as(from), `users/${to}/alerts/${id}`), alert(changes));
  const refused = { kind: 'HANDOVER_REFUSED', text: refusedText };

  it('reach whoever is asked, no matter whose phone notices', async () => {
    await askedAgo(25);
    await assertFails(tell('ana', 'ana', { text: 'Omar is asking you.' }));
    await assertFails(tell('ana', 'ana', { logId: 'two' }));
    await assertFails(tell('ana', 'ana', {}, 'two'));
    await assertFails(tell('ana', 'ana', { sentAt: fromNow(-DAY) }));
    await assertFails(tell('ben', 'ben'));
    await assertFails(tell('omar', 'omar'));
    await assertSucceeds(tell('ana', 'ana'));
  });

  it('go to the next one together with a no', async () => {
    await askedAgo(1);
    const as = database.as('omar');
    const sayNoAndTell = to => writeBatch(as)
      .update(doc(as, handoverPath), { turn: 1, turnStartedAt: serverTimestamp() })
      .set(doc(as, `users/${to}/alerts/one`), alert())
      .commit();
    await assertFails(sayNoAndTell('ben'));
    await assertSucceeds(sayNoAndTell('ana'));
  });

  it('tell the owner once everyone said no, and not before', async () => {
    await askedAgo(71);
    await assertFails(tell('olga', 'olga', refused, 'refused-one'));
    await askedAgo(73);
    await assertFails(tell('olga', 'olga', { ...refused, text: askText }, 'refused-one'));
    await assertFails(tell('olga', 'olga', refused, 'one'));
    await assertFails(tell('ana', 'ana', refused, 'refused-one'));
    await assertSucceeds(tell('olga', 'olga', refused, 'refused-one'));
  });
});

describe('an owner who deletes their profile', () => {
  const helpers = ['omar', 'ana', 'ben'];
  const leave = (organizerIds = helpers) => updateDoc(doc(database.as('olga'), swim), { organizerIds });

  it('can only leave when someone is asked to take over', async () => {
    await given({});
    await assertFails(leave());
    await askedAgo(73);
    await assertFails(leave());
    await askedAgo(1);
    await assertFails(leave(['omar', 'ana']));
    await assertSucceeds(leave());
  });

  it('can start the handover and leave in one save', async () => {
    await given({});
    const as = database.as('olga');
    await assertSucceeds(writeBatch(as)
      .set(doc(as, 'alertLog/two'), log({ sentAt: serverTimestamp() }))
      .set(doc(as, handoverPath), handover({ turnStartedAt: serverTimestamp(), logId: 'two' }))
      .set(doc(as, 'users/omar/alerts/two'), {
        kind: 'HANDOVER', eventId: 'swim', eventName: 'Learn to swim', text: askText, logId: 'two', sentAt: serverTimestamp(), readAt: null,
      })
      .update(doc(as, swim), { organizerIds: helpers })
      .commit());
  });

  it('can’t come back to cancel it or start another one', async () => {
    await given({ [swim]: withoutOwner(), [handoverPath]: handover() });
    const as = database.as('olga');
    await assertFails(setDoc(doc(as, handoverPath), handover({ turnStartedAt: serverTimestamp() })));
    await assertFails(deleteDoc(doc(database.as('olga'), handoverPath)));
    await assertFails(updateDoc(doc(database.as('olga'), swim), { removed: true }));
  });

  it('is replaced by whoever says yes', async () => {
    await given({ [swim]: withoutOwner(), [handoverPath]: handover() });
    await assertFails(accept('ana', {}, helpers));
    await assertSucceeds(accept('omar', {}, helpers));
  });

  it('leaves an event that co-organizers can still run', async () => {
    await given({ [swim]: withoutOwner(), [handoverPath]: handover() });
    await assertSucceeds(updateDoc(doc(database.as('ben'), swim), { place: 'Kinsmen Sports Centre' }));
    await assertFails(updateDoc(doc(database.as('ben'), swim), { organizerIds: ['ben'] }));
    await assertSucceeds(updateDoc(doc(database.as('ben'), swim), { organizerIds: ['omar', 'ana'] }));
  });
});

describe('an event without an owner', () => {
  const takeDown = (uid, changes) => updateDoc(doc(database.as(uid), swim), { removed: true, ...changes });
  const askedLongAgo = handover({ turnStartedAt: fromNow(-73 * HOUR) });

  it('comes down once everyone said no', async () => {
    await given({ [swim]: withoutOwner(), [handoverPath]: handover() });
    await assertFails(takeDown('ana'));
    await given({ [swim]: withoutOwner(), [handoverPath]: askedLongAgo });
    await assertFails(takeDown('eve'));
    await assertFails(takeDown('ana', { spots: 500 }));
    await assertSucceeds(takeDown('ana'));
  });

  it('comes down together with the last no', async () => {
    await given({ [swim]: withoutOwner(), [handoverPath]: handover({ people: ['omar'] }) });
    const as = database.as('omar');
    await assertSucceeds(writeBatch(as)
      .update(doc(as, handoverPath), { turn: 1, turnStartedAt: serverTimestamp() })
      .update(doc(as, swim), { removed: true })
      .commit());
  });

  it('goes ahead when it has started', async () => {
    const started = withoutOwner({ registrationClosesAt: fromNow(-HOUR), startsAt: fromNow(-MINUTE) });
    await given({ [swim]: started, [handoverPath]: askedLongAgo });
    await assertFails(takeDown('ana'));
  });

  it('can’t lose its last organizer, who can take it down instead', async () => {
    await given({ [swim]: withoutOwner({ organizerIds: ['ben'] }), [handoverPath]: handover() });
    await assertFails(updateDoc(doc(database.as('ben'), swim), { organizerIds: [] }));
    await assertSucceeds(takeDown('ben'));
  });

  it('can’t be put back up', async () => {
    await given({ [swim]: withoutOwner({ organizerIds: ['ben'], removed: true }) });
    await assertFails(takeDown('ben', { removed: false }));
  });

  it('stays up as long as it has an owner, whatever the others say', async () => {
    await given({ [handoverPath]: askedLongAgo });
    await assertFails(takeDown('ana'));
    await assertSucceeds(takeDown('olga'));
  });

  it('can be taken down by an admin, also one who helps with it', async () => {
    await given({ [swim]: withoutOwner({ organizerIds: ['omar', 'amir'] }), [handoverPath]: handover(), 'admins/amir': {} });
    await assertSucceeds(takeDown('amir'));
    await given({ [swim]: event({ organizerIds: [...everyone, 'amir'] }) });
    await assertSucceeds(updateDoc(doc(database.as('amir'), swim), { removed: true }));
  });

  it('can still lose a co-organizer to an admin', async () => {
    await given({ [swim]: withoutOwner(), 'admins/amir': {} });
    await assertSucceeds(updateDoc(doc(database.as('amir'), swim), { organizerIds: ['omar', 'ana'] }));
  });
});

describe('telling everyone that an event was taken down', () => {
  it('reaches people whatever happened to their place in the draw', async () => {
    await given({
      [swim]: event({ removed: true }),
      [`${swim}/entries/dan`]: entry('dan', 'Dan', { status: 'CANCELLED' }),
      'alertLog/two': log({ kind: 'EVENT_REMOVED', audience: 'EVERYONE', text: 'It was taken down.' }),
    });
    const alert = {
      kind: 'EVENT_REMOVED', eventId: 'swim', eventName: 'Learn to swim', text: 'It was taken down.', logId: 'two', sentAt: serverTimestamp(), readAt: null,
    };
    await assertFails(setDoc(doc(database.as('olga'), 'users/eve/alerts/two'), alert));
    await assertSucceeds(setDoc(doc(database.as('olga'), 'users/dan/alerts/two'), alert));
  });
});

describe('someone on the list who logs in to another account', () => {
  const agreed = {
    'moves/omar': { to: 'account', agreedAt: fromNow(-1000) },
    'moves/account': { from: 'omar', agreedAt: fromNow(-1000) },
    'users/account': profile('Omar'),
  };
  const account = () => database.as('account', { email: 'omar@example.com', email_verified: true });
  const move = (organizerIds, newPeople, changes) => {
    const as = account();
    return writeBatch(as)
      .update(doc(as, swim), { organizerIds })
      .update(doc(as, handoverPath), { people: newPeople, ...changes })
      .commit();
  };
  const after = ['olga', 'ana', 'ben', 'account'];

  it('keeps their place', async () => {
    await given({ ...agreed, [handoverPath]: handover() });
    await assertSucceeds(getDoc(doc(account(), handoverPath)));
    await assertFails(move(after, ['ana', 'account', 'ben']));
    await assertFails(move(after, ['account', 'ana']));
    await assertFails(move(after, ['eve', 'ana', 'ben']));
    await assertFails(move(after, ['account', 'eve', 'ben']));
    await assertFails(move(after, ['account', 'ana', 'eve']));
    await assertFails(move(after, ['account', 'ana', 'ben', 'eve']));
    await assertFails(move(after, ['account', 'ana', 'ben'], { turnStartedAt: serverTimestamp() }));
    await assertSucceeds(move(after, ['account', 'ana', 'ben']));
  });

  it('can’t take the place of someone who didn’t agree', async () => {
    await given({ ...agreed, 'moves/omar': { to: 'eve', agreedAt: fromNow(-1000) }, [handoverPath]: handover() });
    await assertFails(getDoc(doc(account(), handoverPath)));
    await assertFails(move(after, ['account', 'ana', 'ben']));
    await given({ [swim]: event({ organizerIds: [...everyone, 'account'] }) });
    await assertFails(updateDoc(doc(account(), handoverPath), { people: ['account', 'ana', 'ben'] }));
  });

  it('needs to be a co-organizer in the same save', async () => {
    await given({ ...agreed, [handoverPath]: handover() });
    await assertFails(updateDoc(doc(account(), handoverPath), { people: ['account', 'ana', 'ben'] }));
  });

  it('doesn’t end up on the list twice, or as the owner', async () => {
    await given({ ...agreed, [swim]: event({ organizerIds: [...everyone, 'account'] }), [handoverPath]: handover({ people: ['omar', 'account'] }) });
    await assertFails(move(['olga', 'ana', 'ben', 'account'], ['account', 'account']));
    await given({ [swim]: event({ ownerId: 'account', organizerIds: ['account', 'omar'] }), [handoverPath]: handover({ people: ['omar'] }) });
    await assertFails(move(['account'], ['account']));
  });
});
