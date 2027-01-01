import { describe, it } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { Bytes, doc, increment, serverTimestamp, setDoc, writeBatch } from 'firebase/firestore';
import { DAY, entry, fromNow, invite, joining, openEvent, profile, startDatabase } from './setup.js';

// Each kind of document is saved once as it should be, then once for every way it can be wrong.

const database = startDatabase('fields');
const swim = 'events/swim';
const long = length => 'a'.repeat(length);
const people = { 'users/olga': profile('Olga'), 'users/ana': profile('Ana') };

/** Makes one test for each wrong value, plus one for the document as it should be. */
const check = (save, wrong) => {
  it('is saved when everything is right', () => assertSucceeds(save({})));
  for (const [problem, changes] of Object.entries(wrong)) {
    it(`is refused with ${problem}`, () => assertFails(save(changes)));
  }
};

describe('a profile', () => check(
  changes => setDoc(doc(database.as('ana'), 'users/ana'), profile('Ana', { createdAt: serverTimestamp(), ...changes })),
  {
    'a name that is too long': { name: long(81) },
    'an email that is too long': { email: `${long(250)}@example.com` },
    'a space in the email': { email: 'ana @example.com' },
    'a phone number with letters': { phone: '780call' },
    'a notification choice that isn’t yes or no': { wantsNotifications: 'yes' },
    'a made-up creation time': { createdAt: fromNow(-DAY) },
  },
));

describe('a new event', () => check(
  async changes => {
    await database.given(people);
    return setDoc(doc(database.as('olga'), swim), openEvent({ createdAt: serverTimestamp(), ...changes }));
  },
  {
    'an extra field': { featured: true },
    'a name that is too long': { name: long(81) },
    'a description that is too long': { description: long(2001) },
    'a missing description': { description: null },
    'a repeat that isn’t yes or no': { repeatsWeekly: 'Mondays' },
    'a privacy choice that isn’t yes or no': { inviteOnly: null },
    'an account choice that isn’t yes or no': { verifiedOnly: 'yes' },
    'a location choice that isn’t yes or no': { needsLocation: 1 },
    'a start time that isn’t a time': { startsAt: 'tomorrow' },
    'an end before the start': { endsAt: fromNow(9 * DAY) },
    'an end that isn’t a time': { endsAt: 'late' },
    'a negative price': { priceCents: -1 },
    'half a cent': { priceCents: 10.5 },
    'half a spot': { spots: 1.5 },
    'more spots than any event has': { spots: 10_001 },
    'a waiting list limit of zero': { waitingListLimit: 0 },
    'no days to answer': { answerDays: 0 },
    'too many days to answer': { answerDays: 31 },
    'another owner': { ownerId: 'ana' },
    'other organizers already on it': { organizerIds: ['olga', 'ana'] },
    'spots already taken': { takenSpots: 1 },
    'a draw that already happened': { drawnAt: fromNow(-DAY) },
    'names that were never in a draw': { drawnFrom: 3 },
    'names that were never picked': { drawnNames: 1 },
    'a removal': { removed: true },
    'a poster that doesn’t exist': { hasPoster: true },
    'a made-up creation time': { createdAt: fromNow(-DAY) },
  },
));

describe('an entry', () => check(
  async changes => {
    await database.given({ ...people, [swim]: openEvent() });
    const phone = database.as('ana');
    return writeBatch(phone)
      .set(doc(phone, `${swim}/entries/ana`), joining('ana', 'Ana', changes))
      .update(doc(phone, swim), { waitingCount: increment(1) })
      .commit();
  },
  {
    'an extra field': { lucky: true },
    'another person’s ID': { userId: 'olga' },
    'another event’s ID': { eventId: 'chess' },
    'another email': { email: 'other@example.com' },
    'a made-up time of joining': { joinedAt: fromNow(-DAY) },
    'a time of being picked': { selectedAt: serverTimestamp() },
    'an answer': { answeredAt: serverTimestamp() },
    'a cancellation': { cancelledBy: 'ENTRANT' },
    'a result that was already turned over': { seenDrawAt: fromNow(-DAY) },
  },
));

describe('an invite', () => check(
  async changes => {
    await database.given({ ...people, [swim]: openEvent({ inviteOnly: true }) });
    return setDoc(
      doc(database.as('olga'), `${swim}/invites/ana`),
      invite('ana', 'Ana', 'WAITING_LIST', { invitedAt: serverTimestamp(), ...changes }),
    );
  },
  {
    'an extra field': { urgent: true },
    'another person’s ID': { userId: 'ben' },
    'another event’s ID': { eventId: 'chess' },
    'another event’s name': { eventName: 'Chess club' },
    'no name': { name: '' },
    'a kind that doesn’t exist': { kind: 'WINNER' },
    'an answer filled in for them': { status: 'ACCEPTED' },
    'another sender': { invitedBy: 'omar' },
    'a code that nobody scanned': { code: 'Qw3rTyUiOpAsDfGhJkL9' },
    'a made-up time': { invitedAt: fromNow(-DAY) },
    'a time they answered': { answeredAt: serverTimestamp() },
  },
));

describe('a comment', () => check(
  async changes => {
    await database.given({ ...people, [swim]: openEvent() });
    return setDoc(doc(database.as('ana'), `${swim}/comments/one`), {
      authorId: 'ana', authorName: 'Ana', text: 'Is parking free?', byOrganizer: false, createdAt: serverTimestamp(), ...changes,
    });
  },
  {
    'an extra field': { likes: 100 },
    'another author’s ID': { authorId: 'olga' },
    'another author’s name': { authorName: 'Olga' },
    'text that is too long': { text: long(501) },
    'a made-up time': { createdAt: fromNow(-DAY) },
  },
));

describe('a poster', () => check(
  async changes => {
    await database.given({ ...people, [swim]: openEvent() });
    const phone = database.as('olga');
    return writeBatch(phone)
      .set(doc(phone, 'posters/swim'), {
        eventId: 'swim', image: Bytes.fromUint8Array(new Uint8Array(10)), zoom: 1, x: 0, y: 0,
        background: '#E8502A', corners: false, updatedAt: serverTimestamp(), ...changes,
      })
      .update(doc(phone, swim), { hasPoster: true })
      .commit();
  },
  {
    'an extra field': { credit: 'me' },
    'another event’s ID': { eventId: 'chess' },
    'an empty picture': { image: Bytes.fromUint8Array(new Uint8Array(0)) },
    'a link instead of a picture': { image: 'https://example.com/poster.png' },
    'too much zoom': { zoom: 3.1 },
    'no zoom': { zoom: 0 },
    'a position that isn’t a number': { x: 'left' },
    'a colour that isn’t a colour': { background: 'orange' },
    'a corner choice that isn’t yes or no': { corners: 'on' },
    'a made-up time': { updatedAt: fromNow(-DAY) },
  },
));

const message = {
  eventId: 'swim', eventName: 'Learn to swim', senderId: 'olga', senderName: 'Olga', kind: 'MESSAGE',
  audience: 'WAITING', text: 'Bring a towel.', recipients: 1,
};
const waitingAna = { ...people, [swim]: openEvent({ waitingCount: 1 }), [`${swim}/entries/ana`]: entry('ana', 'Ana') };

describe('a line in the log', () => check(
  async changes => {
    await database.given(waitingAna);
    return setDoc(doc(database.as('olga'), 'alertLog/one'), { ...message, sentAt: serverTimestamp(), ...changes });
  },
  {
    'an extra field': { hidden: true },
    'another event’s name': { eventName: 'Chess club' },
    'another sender’s ID': { senderId: 'ana' },
    'another sender’s name': { senderName: 'Ana' },
    'a kind that doesn’t exist': { kind: 'ADVERT' },
    'an audience that doesn’t exist': { audience: 'NOBODY' },
    'no text': { text: '' },
    'half a person': { recipients: 0.5 },
    'nobody to send it to': { recipients: 0 },
    'a made-up time': { sentAt: fromNow(-DAY) },
  },
));

describe('an alert', () => check(
  async changes => {
    await database.given({ ...waitingAna, 'alertLog/one': { ...message, sentAt: fromNow(-1_000) } });
    return setDoc(doc(database.as('olga'), 'users/ana/alerts/one'), {
      kind: 'MESSAGE', eventId: 'swim', eventName: 'Learn to swim', text: 'Bring a towel.', logId: 'one',
      sentAt: serverTimestamp(), readAt: null, ...changes,
    });
  },
  {
    'an extra field': { link: 'https://example.com' },
    'another event’s name': { eventName: 'Chess club' },
    'a kind that isn’t the one in the log': { kind: 'CHOSEN' },
    'a made-up time': { sentAt: fromNow(-DAY) },
    'a mark that it was already read': { readAt: serverTimestamp() },
  },
));

describe('a contact', () => check(
  async changes => {
    await database.given(people);
    return setDoc(doc(database.as('ana'), 'contacts/email:ana@example.com/people/ana'), { name: 'Ana', ...changes });
  },
  {
    'an extra field': { phone: '7805550100' },
    'another name': { name: 'Olga' },
  },
));
