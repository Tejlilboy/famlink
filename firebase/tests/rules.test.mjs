// Firestore security rules tests. Run:  cd firebase/tests && npm install && npm test
// (Needs Java 21+ for the Firestore emulator.)
import { readFileSync } from 'node:fs';
import { after, before, beforeEach, describe, test } from 'node:test';
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import {
  Bytes, collection, deleteDoc, doc, getDoc, getDocs, limit, query, serverTimestamp, setDoc, updateDoc,
  Timestamp,
} from 'firebase/firestore';

const PK = 'A'.repeat(43) + '='; // 44 chars, like base64 of a 32-byte key
let env;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-famlink',
    firestore: { rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8') },
  });
});
after(async () => { await env.cleanup(); });
beforeEach(async () => { await env.clearFirestore(); });

const as = (uid) => env.authenticatedContext(uid).firestore();
const anon = () => env.unauthenticatedContext().firestore();
const seed = (fn) => env.withSecurityRulesDisabled((ctx) => fn(ctx.firestore()));
const msg = (from) => ({ from, n: 'nonce', c: 'ciphertext', sentAt: serverTimestamp() });

describe('users + trusted', () => {
  test('I can write my own FCM token, nobody else can read it', async () => {
    await assertSucceeds(setDoc(doc(as('alice'), 'users/alice'), { fcmToken: 't' }));
    await assertFails(getDoc(doc(as('bob'), 'users/alice')));
    await assertFails(setDoc(doc(as('bob'), 'users/alice'), { fcmToken: 'evil' }));
  });

  test('users cannot be listed', async () => {
    await assertFails(getDocs(query(collection(as('alice'), 'users'), limit(10))));
  });

  test('extra fields on the user doc are rejected', async () => {
    await assertFails(setDoc(doc(as('alice'), 'users/alice'), { fcmToken: 't', name: 'Alice' }));
  });

  test('only I can add to my trusted list', async () => {
    await assertSucceeds(setDoc(doc(as('alice'), 'users/alice/trusted/bob'), { addedAt: serverTimestamp() }));
    await assertFails(setDoc(doc(as('bob'), 'users/alice/trusted/bob'), { addedAt: serverTimestamp() }));
  });

  test('cannot trust yourself', async () => {
    await assertFails(setDoc(doc(as('alice'), 'users/alice/trusted/alice'), { addedAt: serverTimestamp() }));
  });
});

describe('inbox', () => {
  test('a trusted contact can send', async () => {
    await seed((db) => setDoc(doc(db, 'users/alice/trusted/bob'), { addedAt: Timestamp.now() }));
    await assertSucceeds(setDoc(doc(as('bob'), 'inboxes/alice/messages/m1'), msg('bob')));
  });

  test('a stranger cannot send', async () => {
    await assertFails(setDoc(doc(as('mallory'), 'inboxes/alice/messages/m1'), msg('mallory')));
  });

  test('cannot pretend to be someone else', async () => {
    await seed((db) => setDoc(doc(db, 'users/alice/trusted/bob'), { addedAt: Timestamp.now() }));
    await seed((db) => setDoc(doc(db, 'users/alice/trusted/carol'), { addedAt: Timestamp.now() }));
    await assertFails(setDoc(doc(as('bob'), 'inboxes/alice/messages/m1'), msg('carol')));
  });

  test('client cannot fake the timestamp', async () => {
    await seed((db) => setDoc(doc(db, 'users/alice/trusted/bob'), { addedAt: Timestamp.now() }));
    await assertFails(setDoc(doc(as('bob'), 'inboxes/alice/messages/m1'), { ...msg('bob'), sentAt: Timestamp.now() }));
  });

  test('extra fields (e.g. plaintext) are rejected', async () => {
    await seed((db) => setDoc(doc(db, 'users/alice/trusted/bob'), { addedAt: Timestamp.now() }));
    await assertFails(setDoc(doc(as('bob'), 'inboxes/alice/messages/m1'), { ...msg('bob'), text: 'hi' }));
  });

  test('sender cannot overwrite a message (no updates)', async () => {
    await seed((db) => setDoc(doc(db, 'users/alice/trusted/bob'), { addedAt: Timestamp.now() }));
    await assertSucceeds(setDoc(doc(as('bob'), 'inboxes/alice/messages/m1'), msg('bob')));
    await assertFails(setDoc(doc(as('bob'), 'inboxes/alice/messages/m1'), msg('bob')));
  });

  test('only the owner can read, with a limit', async () => {
    const q = (db, n) => query(collection(db, 'inboxes/alice/messages'), limit(n));
    await assertSucceeds(getDocs(q(as('alice'), 100)));
    await assertFails(getDocs(collection(as('alice'), 'inboxes/alice/messages'))); // no limit
    await assertFails(getDocs(q(as('alice'), 500)));
    await assertFails(getDocs(q(as('bob'), 10)));
  });

  test('only the owner can delete', async () => {
    await seed((db) => setDoc(doc(db, 'inboxes/alice/messages/m1'), { from: 'bob', n: 'x', c: 'y', sentAt: Timestamp.now() }));
    await assertFails(deleteDoc(doc(as('bob'), 'inboxes/alice/messages/m1')));
    await assertSucceeds(deleteDoc(doc(as('alice'), 'inboxes/alice/messages/m1')));
  });

  test('removing trust blocks further messages', async () => {
    await seed((db) => setDoc(doc(db, 'users/alice/trusted/bob'), { addedAt: Timestamp.now() }));
    await assertSucceeds(deleteDoc(doc(as('alice'), 'users/alice/trusted/bob')));
    await assertFails(setDoc(doc(as('bob'), 'inboxes/alice/messages/m2'), msg('bob')));
  });

  test('signed-out users can do nothing', async () => {
    await assertFails(setDoc(doc(anon(), 'inboxes/alice/messages/m1'), msg('x')));
  });
});

describe('media (photos & voice notes)', () => {
  const media = (from, size = 1000) => ({
    from, n: 'nonce', c: Bytes.fromUint8Array(new Uint8Array(size)), sentAt: serverTimestamp(),
  });
  const trustBob = () => seed((db) => setDoc(doc(db, 'users/alice/trusted/bob'), { addedAt: Timestamp.now() }));

  test('a trusted contact can upload, the owner can read and delete', async () => {
    await trustBob();
    await assertSucceeds(setDoc(doc(as('bob'), 'inboxes/alice/media/p1'), media('bob')));
    await assertSucceeds(getDoc(doc(as('alice'), 'inboxes/alice/media/p1')));
    await assertSucceeds(deleteDoc(doc(as('alice'), 'inboxes/alice/media/p1')));
  });

  test('strangers cannot upload; others cannot read', async () => {
    await assertFails(setDoc(doc(as('mallory'), 'inboxes/alice/media/p1'), media('mallory')));
    await seed((db) => setDoc(doc(db, 'inboxes/alice/media/p2'), { from: 'bob', n: 'x', c: Bytes.fromUint8Array(new Uint8Array(4)), sentAt: Timestamp.now() }));
    await assertFails(getDoc(doc(as('bob'), 'inboxes/alice/media/p2')));
  });

  test('media must be bytes and under the size cap', async () => {
    await trustBob();
    await assertFails(setDoc(doc(as('bob'), 'inboxes/alice/media/p1'), { ...media('bob'), c: 'base64text' }));
    await assertFails(setDoc(doc(as('bob'), 'inboxes/alice/media/p1'), media('bob', 960000)));
  });

  test('media cannot be listed, even by the owner', async () => {
    await assertFails(getDocs(query(collection(as('alice'), 'inboxes/alice/media'), limit(10))));
  });
});

describe('pairing codes', () => {
  const CODE = 'pairing/FAM-7K2Q-9XWD';
  const offer = (uid) => ({ uid, pk: PK, name: 'Alice', av: '0:', createdAt: serverTimestamp() });
  const resp = (uid) => ({ uid, pk: PK, name: 'Bob', av: '1:star' });

  test('create my own code', async () => {
    await assertSucceeds(setDoc(doc(as('alice'), CODE), offer('alice')));
  });

  test('cannot create a code as someone else, or with a bad format', async () => {
    await assertFails(setDoc(doc(as('mallory'), CODE), offer('alice')));
    await assertFails(setDoc(doc(as('alice'), 'pairing/FAM-0000-OOOO'), offer('alice')));
  });

  test('someone with the code can read it and respond once', async () => {
    await assertSucceeds(setDoc(doc(as('alice'), CODE), offer('alice')));
    await assertSucceeds(getDoc(doc(as('bob'), CODE)));
    await assertSucceeds(updateDoc(doc(as('bob'), CODE), { resp: resp('bob') }));
    await assertFails(updateDoc(doc(as('carol'), CODE), { resp: resp('carol') })); // single use
  });

  test('cannot respond as someone else or change the offer', async () => {
    await assertSucceeds(setDoc(doc(as('alice'), CODE), offer('alice')));
    await assertFails(updateDoc(doc(as('bob'), CODE), { resp: resp('carol') }));
    await assertFails(updateDoc(doc(as('bob'), CODE), { pk: PK.replace('A', 'B') }));
  });

  test('expired codes cannot be read or answered', async () => {
    const old = Timestamp.fromMillis(Date.now() - 6 * 60 * 1000);
    await seed((db) => setDoc(doc(db, CODE), { uid: 'alice', pk: PK, name: 'Alice', av: '0:', createdAt: old }));
    await assertFails(getDoc(doc(as('bob'), CODE)));
    await assertFails(updateDoc(doc(as('bob'), CODE), { resp: resp('bob') }));
    await assertSucceeds(getDoc(doc(as('alice'), CODE))); // owner can still see/clean up
  });

  test('codes cannot be listed', async () => {
    await assertFails(getDocs(query(collection(as('bob'), 'pairing'), limit(10))));
  });

  test('only the owner deletes the code', async () => {
    await assertSucceeds(setDoc(doc(as('alice'), CODE), offer('alice')));
    await assertFails(deleteDoc(doc(as('bob'), CODE)));
    await assertSucceeds(deleteDoc(doc(as('alice'), CODE)));
  });
});
