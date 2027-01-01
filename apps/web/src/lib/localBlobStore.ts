/**
 * Owner-scoped IndexedDB blob store for offline-first invoice attachments on web.
 * Files are written here BEFORE remote upload so poor connectivity never drops a bill.
 */

const DB_NAME = 'billsafe_local_blobs_v1';
const DB_VERSION = 1;
const STORE_NAME = 'blobs';

export interface StoredLocalBlob {
  key: string; // `${ownerUid}:${attachmentId}`
  ownerUid: string;
  attachmentId: string;
  fileName: string;
  mimeType: string;
  bytes: Uint8Array;
  savedAtMs: number;
}

function makeKey(ownerUid: string, attachmentId: string): string {
  return `${ownerUid}:${attachmentId}`;
}

function openBlobDb(): Promise<IDBDatabase | null> {
  if (typeof indexedDB === 'undefined') return Promise.resolve(null);
  return new Promise((resolve) => {
    try {
      const req = indexedDB.open(DB_NAME, DB_VERSION);
      req.onupgradeneeded = () => {
        const db = req.result;
        if (!db.objectStoreNames.contains(STORE_NAME)) {
          const store = db.createObjectStore(STORE_NAME, { keyPath: 'key' });
          store.createIndex('ownerUid', 'ownerUid', { unique: false });
        }
      };
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => resolve(null);
    } catch {
      resolve(null);
    }
  });
}

export async function putLocalBlob(entry: {
  ownerUid: string;
  attachmentId: string;
  fileName: string;
  mimeType: string;
  bytes: Uint8Array;
}): Promise<boolean> {
  const db = await openBlobDb();
  if (!db) return false;
  return new Promise((resolve) => {
    try {
      const tx = db.transaction(STORE_NAME, 'readwrite');
      const store = tx.objectStore(STORE_NAME);
      const record: StoredLocalBlob = {
        key: makeKey(entry.ownerUid, entry.attachmentId),
        ownerUid: entry.ownerUid,
        attachmentId: entry.attachmentId,
        fileName: entry.fileName,
        mimeType: entry.mimeType,
        bytes: entry.bytes.slice(),
        savedAtMs: Date.now(),
      };
      store.put(record);
      tx.oncomplete = () => {
        db.close();
        resolve(true);
      };
      tx.onerror = () => {
        db.close();
        resolve(false);
      };
    } catch {
      db.close();
      resolve(false);
    }
  });
}

export async function getLocalBlob(
  ownerUid: string,
  attachmentId: string
): Promise<{ bytes: Uint8Array; mimeType: string; fileName: string } | null> {
  const db = await openBlobDb();
  if (!db) return null;
  return new Promise((resolve) => {
    try {
      const tx = db.transaction(STORE_NAME, 'readonly');
      const store = tx.objectStore(STORE_NAME);
      const req = store.get(makeKey(ownerUid, attachmentId));
      req.onsuccess = () => {
        const res = req.result as StoredLocalBlob | undefined;
        db.close();
        if (!res || res.ownerUid !== ownerUid) {
          resolve(null);
          return;
        }
        resolve({
          bytes: res.bytes instanceof Uint8Array ? res.bytes : new Uint8Array(res.bytes),
          mimeType: res.mimeType,
          fileName: res.fileName,
        });
      };
      req.onerror = () => {
        db.close();
        resolve(null);
      };
    } catch {
      db.close();
      resolve(null);
    }
  });
}

export async function deleteLocalBlob(ownerUid: string, attachmentId: string): Promise<void> {
  const db = await openBlobDb();
  if (!db) return;
  return new Promise((resolve) => {
    try {
      const tx = db.transaction(STORE_NAME, 'readwrite');
      tx.objectStore(STORE_NAME).delete(makeKey(ownerUid, attachmentId));
      tx.oncomplete = () => {
        db.close();
        resolve();
      };
      tx.onerror = () => {
        db.close();
        resolve();
      };
    } catch {
      db.close();
      resolve();
    }
  });
}

export async function deleteOwnerLocalBlobs(ownerUid: string): Promise<void> {
  const db = await openBlobDb();
  if (!db) return;
  return new Promise((resolve) => {
    try {
      const tx = db.transaction(STORE_NAME, 'readwrite');
      const index = tx.objectStore(STORE_NAME).index('ownerUid');
      const req = index.openKeyCursor(IDBKeyRange.only(ownerUid));
      req.onsuccess = () => {
        const cursor = req.result;
        if (cursor) {
          tx.objectStore(STORE_NAME).delete(cursor.primaryKey);
          cursor.continue();
        }
      };
      tx.oncomplete = () => {
        db.close();
        resolve();
      };
      tx.onerror = () => {
        db.close();
        resolve();
      };
    } catch {
      db.close();
      resolve();
    }
  });
}
