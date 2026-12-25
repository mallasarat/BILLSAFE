/**
 * Firestore Security Rules Emulator Test Suite for BillSafe Phase 2.
 *
 * Requires (not installed by default in this repo):
 *   npm i -D @firebase/rules-unit-testing firebase-tools
 * Run:
 *   npx firebase emulators:exec --only firestore "node --test tests/firestore.rules.test.mjs"
 */
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { after, before, beforeEach, test } from 'node:test';
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import { doc, getDoc, serverTimestamp, setDoc, deleteDoc } from 'firebase/firestore';

const RULES_PATH = path.resolve(process.cwd(), 'apps/android/firestore.rules');
const PROJECT_ID = 'billsafe-rules-test';

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: fs.readFileSync(RULES_PATH, 'utf8'),
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  await testEnv?.cleanup();
});

function validAsset(uid, id, overrides = {}) {
  return {
    id,
    uid,
    schemaVersion: 2,
    updatedAtMs: 1760000000000,
    updatedAt: serverTimestamp(),
    deletedAtMs: null,
    version: 1,
    name: 'Voltas 1.5T AC',
    ...overrides,
  };
}

test('owner can create, update with higher version, tombstone, and delete v2 asset', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  const ref = doc(aliceDb, 'users/alice/assets/asset-1');

  await assertSucceeds(setDoc(ref, validAsset('alice', 'asset-1')));
  await assertSucceeds(
    setDoc(ref, validAsset('alice', 'asset-1', { version: 2, deletedAtMs: 1760000005000, updatedAtMs: 1760000005000 }))
  );
  // Version regression must fail
  await assertFails(setDoc(ref, validAsset('alice', 'asset-1', { version: 1 })));
  // Owner can hard delete (used during account deletion)
  await assertSucceeds(deleteDoc(ref));
});

test('user cannot read or write another user v2 records', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  const bobDb = testEnv.authenticatedContext('bob').firestore();

  await assertSucceeds(setDoc(doc(aliceDb, 'users/alice/assets/asset-1'), validAsset('alice', 'asset-1')));
  await assertFails(getDoc(doc(bobDb, 'users/alice/assets/asset-1')));
  await assertFails(setDoc(doc(bobDb, 'users/alice/assets/asset-1'), validAsset('alice', 'asset-1')));
  await assertFails(setDoc(doc(bobDb, 'users/bob/assets/asset-1'), validAsset('alice', 'asset-1')));
});

test('rejects invalid schemaVersion, mismatched record id, and disallowed subcollection', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  await assertFails(
    setDoc(doc(aliceDb, 'users/alice/assets/asset-1'), validAsset('alice', 'asset-1', { schemaVersion: 1 }))
  );
  await assertFails(
    setDoc(doc(aliceDb, 'users/alice/assets/asset-1'), validAsset('alice', 'asset-other'))
  );
  await assertFails(
    setDoc(doc(aliceDb, 'users/alice/secret_notes/note-1'), validAsset('alice', 'note-1'))
  );
});

test('enforces inbound_tokens uniqueness and prevents cross-user token reads', async () => {
  const token = 'bs-0123456789abcdef0123456789abcdef';
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  const bobDb = testEnv.authenticatedContext('bob').firestore();

  await assertSucceeds(
    setDoc(doc(aliceDb, `inbound_tokens/${token}`), {
      uid: 'alice',
      createdAt: serverTimestamp(),
    })
  );
  // Bob cannot claim Alice's token or read Alice's mapping
  await assertFails(
    setDoc(doc(bobDb, `inbound_tokens/${token}`), {
      uid: 'bob',
      createdAt: serverTimestamp(),
    })
  );
  await assertFails(getDoc(doc(bobDb, `inbound_tokens/${token}`)));
  // Alice can read and delete her own token
  await assertSucceeds(getDoc(doc(aliceDb, `inbound_tokens/${token}`)));
  await assertSucceeds(deleteDoc(doc(aliceDb, `inbound_tokens/${token}`)));
  // Weak token format rejected
  await assertFails(
    setDoc(doc(aliceDb, 'inbound_tokens/bs-short'), {
      uid: 'alice',
      createdAt: serverTimestamp(),
    })
  );
});

test('denies unauthenticated access to all collections', async () => {
  const anonDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(getDoc(doc(anonDb, 'users/alice')));
  await assertFails(getDoc(doc(anonDb, 'users/alice/assets/asset-1')));
  await assertFails(getDoc(doc(anonDb, 'vault_states/alice')));
  await assertFails(getDoc(doc(anonDb, 'web_vault_states/alice')));
});

test('owner can read and delete legacy web_vault_states and v2 profile; others cannot', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  const bobDb = testEnv.authenticatedContext('bob').firestore();
  const webRef = doc(aliceDb, 'web_vault_states/alice');
  const bobWebRef = doc(bobDb, 'web_vault_states/alice');
  const profileRef = doc(aliceDb, 'users/alice');
  const bobProfileRef = doc(bobDb, 'users/alice');

  await assertSucceeds(
    setDoc(webRef, {
      uid: 'alice',
      stateJson: '{}',
      updatedAt: serverTimestamp(),
      schemaVersion: 1,
    })
  );
  await assertSucceeds(getDoc(webRef));
  await assertFails(getDoc(bobWebRef));
  await assertFails(deleteDoc(bobWebRef));
  await assertSucceeds(deleteDoc(webRef));

  await assertSucceeds(
    setDoc(profileRef, {
      uid: 'alice',
      schemaVersion: 2,
      updatedAtMs: 1760000000000,
      updatedAt: serverTimestamp(),
      version: 1,
    })
  );
  await assertFails(deleteDoc(bobProfileRef));
  await assertSucceeds(deleteDoc(profileRef));
});
