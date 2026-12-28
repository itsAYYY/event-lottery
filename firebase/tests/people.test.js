import { describe, it } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { collection, deleteDoc, doc, getDoc, getDocs, serverTimestamp, setDoc, updateDoc, writeBatch } from 'firebase/firestore';
import { profile, startDatabase } from './setup.js';

const database = startDatabase('people');
const newProfile = (name, changes) => profile(name, { createdAt: serverTimestamp(), ...changes });

describe('profiles', () => {
  it('lets someone create, read, change and delete their own', async () => {
    const mine = doc(database.as('ana'), 'users/ana');
    await assertSucceeds(setDoc(mine, newProfile('Ana')));
    await assertSucceeds(getDoc(mine));
    await assertSucceeds(updateDoc(mine, { name: 'Ana Maria', phone: '+17805550100' }));
    await assertSucceeds(deleteDoc(mine));
  });

  it('hides everyone else’s', async () => {
    await database.given({ 'users/ana': profile('Ana') });
    await assertFails(getDoc(doc(database.as('ben'), 'users/ana')));
    await assertFails(getDocs(collection(database.as('ben'), 'users')));
    await assertFails(getDoc(doc(database.signedOut(), 'users/ana')));
  });

  it('can’t be created or changed for someone else', async () => {
    await database.given({ 'users/ana': profile('Ana') });
    await assertFails(setDoc(doc(database.as('ben'), 'users/cara'), newProfile('Cara')));
    await assertFails(updateDoc(doc(database.as('ben'), 'users/ana'), { name: 'Oops' }));
    await assertFails(deleteDoc(doc(database.as('ben'), 'users/ana')));
  });

  it('stay valid when they change, and keep the day they were created', async () => {
    await database.given({ 'users/ana': profile('Ana') });
    const mine = doc(database.as('ana'), 'users/ana');
    await assertFails(updateDoc(mine, { name: '' }));
    await assertFails(updateDoc(mine, { createdAt: serverTimestamp() }));
  });

  it('need a name and a real email', async () => {
    const mine = doc(database.as('ana'), 'users/ana');
    await assertFails(setDoc(mine, newProfile('Ana', { name: '' })));
    await assertFails(setDoc(mine, newProfile('Ana', { email: 'ana' })));
    await assertFails(setDoc(mine, newProfile('Ana', { phone: 'call me' })));
  });

  it('only take emails in lower case, so one address has one spelling', async () => {
    await assertFails(setDoc(doc(database.as('ana'), 'users/ana'), newProfile('Ana', { email: 'Ana@Example.com' })));
  });

  it('can’t hold anything extra, like a role', async () => {
    await assertFails(setDoc(doc(database.as('ana'), 'users/ana'), newProfile('Ana', { admin: true })));
  });

  it('can be read and removed by an admin', async () => {
    await database.given({ 'admins/amir': {}, 'users/ana': profile('Ana') });
    await assertSucceeds(getDocs(collection(database.as('amir'), 'users')));
    await assertSucceeds(deleteDoc(doc(database.as('amir'), 'users/ana')));
  });
});

describe('admins', () => {
  it('can’t be made from the app, not even by an admin', async () => {
    await database.given({ 'admins/amir': {} });
    await assertFails(setDoc(doc(database.as('ana'), 'admins/ana'), {}));
    await assertFails(setDoc(doc(database.as('amir'), 'admins/ana'), {}));
  });

  it('lets everyone check whether they are one', async () => {
    await assertSucceeds(getDoc(doc(database.as('ana'), 'admins/ana')));
    await assertFails(getDoc(doc(database.as('ana'), 'admins/amir')));
  });
});

describe('finding someone to invite', () => {
  const saveWithContacts = (uid, person, contacts) => {
    const phone = database.as(uid);
    const batch = writeBatch(phone);
    batch.set(doc(phone, `users/${uid}`), person);
    contacts.forEach(contact => batch.set(doc(phone, `contacts/${contact}/people/${uid}`), { name: person.name }));
    return batch.commit();
  };

  it('works by exact name, email or phone', async () => {
    await assertSucceeds(saveWithContacts(
      'ana',
      newProfile('Ana', { phone: '+17805550100' }),
      ['name:ana', 'email:ana@example.com', 'phone:+17805550100'],
    ));
    const found = await assertSucceeds(getDocs(collection(database.as('olga'), 'contacts/email:ana@example.com/people')));
    if (found.docs[0].id !== 'ana') throw new Error('Expected to find ana');
  });

  it('finds two people who share a phone number or email', async () => {
    await assertSucceeds(saveWithContacts('ana', newProfile('Ana', { email: 'home@example.com' }), ['email:home@example.com']));
    await assertSucceeds(saveWithContacts('ben', newProfile('Ben', { email: 'home@example.com' }), ['email:home@example.com']));
  });

  it('doesn’t let anyone pretend to have another person’s email', async () => {
    await assertFails(saveWithContacts('ben', newProfile('Ben'), ['email:ana@example.com']));
  });

  it('works for names with letters that the rules can’t compare', async () => {
    await assertSucceeds(saveWithContacts('eva', newProfile('Éva', { email: 'eva@example.com' }), ['name:éva']));
    await assertFails(saveWithContacts('ben', newProfile('Ben'), ['name:éva']));
    await assertFails(saveWithContacts('ana', newProfile('Ána', { email: 'ana@example.com' }), ['email:ben@example.com']));
  });

  it('can’t be used to list everyone', async () => {
    await assertFails(getDocs(collection(database.as('olga'), 'contacts')));
  });
});
