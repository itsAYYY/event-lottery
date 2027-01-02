import { readFileSync } from 'node:fs';
import { after, before, beforeEach } from 'node:test';
import { initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { doc, serverTimestamp, setDoc, setLogLevel, Timestamp } from 'firebase/firestore';

// The rules refuse a lot of things on purpose here, and each refusal would print a warning.
setLogLevel('error');

export const MINUTE = 60 * 1000;
export const DAY = 24 * 60 * MINUTE;

/** A moment this many milliseconds from now. Negative means in the past. */
export const fromNow = milliseconds => Timestamp.fromMillis(Date.now() + milliseconds);

/**
 * Starts an empty database for one test file. Each file uses its own project name, so files can run
 * side by side.
 */
export function startDatabase(name) {
  let environment;
  before(async () => {
    environment = await initializeTestEnvironment({
      projectId: `demo-${name}`,
      firestore: { rules: readFileSync('firestore.rules', 'utf8'), host: '127.0.0.1', port: 8080 },
    });
  });
  beforeEach(() => environment.clearFirestore());
  after(() => environment.cleanup());

  return {
    /**
     * The database as this person's phone sees it, with the rules on. [token] is what Firebase says about
     * their account. Without it they only have the phone's own account.
     */
    as: (uid, token) => environment.authenticatedContext(uid, token).firestore(),
    signedOut: () => environment.unauthenticatedContext().firestore(),
    /** Puts documents in place before a test, with the rules off. */
    given: documents => environment.withSecurityRulesDisabled(async context => {
      for (const [path, data] of Object.entries(documents)) await setDoc(doc(context.firestore(), path), data);
    }),
  };
}

export const profile = (name, changes = {}) => ({
  name,
  email: `${name.toLowerCase()}@example.com`,
  phone: null,
  wantsNotifications: true,
  createdAt: fromNow(-30 * DAY),
  ...changes,
});

/** An event run by olga, with registration open. */
export const openEvent = (changes = {}) => ({
  name: 'Learn to swim',
  description: 'Six lessons for adults.',
  place: 'Riverside Rec Centre',
  startsAt: fromNow(10 * DAY),
  endsAt: null,
  repeatsWeekly: true,
  priceCents: 1500,
  ownerId: 'olga',
  ownerName: 'Olga',
  organizerIds: ['olga'],
  inviteOnly: false,
  verifiedOnly: false,
  registrationOpensAt: fromNow(-DAY),
  registrationClosesAt: fromNow(DAY),
  spots: 2,
  waitingListLimit: null,
  needsLocation: false,
  answerDays: 3,
  waitingCount: 0,
  takenSpots: 0,
  drawnAt: null,
  drawnFrom: 0,
  drawnNames: 0,
  hasPoster: false,
  removed: false,
  createdAt: fromNow(-2 * DAY),
  ...changes,
});

/** The same event after registration closed. */
export const closedEvent = (changes = {}) => openEvent({
  registrationOpensAt: fromNow(-5 * DAY),
  registrationClosesAt: fromNow(-MINUTE),
  ...changes,
});

/** Someone's place in the draw, as it's already saved. */
export const entry = (uid, name, changes = {}) => ({
  userId: uid,
  eventId: 'swim',
  name,
  email: `${name.toLowerCase()}@example.com`,
  status: 'WAITING',
  joinedAt: fromNow(-2 * DAY),
  location: null,
  selectedAt: null,
  answeredAt: null,
  cancelledBy: null,
  seenDrawAt: null,
  ...changes,
});

/** The entry a phone sends when someone joins now. */
export const joining = (uid, name, changes = {}) => entry(uid, name, { joinedAt: serverTimestamp(), ...changes });

export const invite = (uid, name, kind, changes = {}) => ({
  userId: uid,
  eventId: 'swim',
  eventName: 'Learn to swim',
  name,
  kind,
  status: 'PENDING',
  invitedBy: 'olga',
  invitedAt: fromNow(-DAY),
  answeredAt: null,
  code: null,
  ...changes,
});
