import { defineStorage } from '@aws-amplify/backend';

/**
 * BillSafe Private Per-User S3 Storage.
 * - Strictly scoped to the signed-in Cognito Identity Pool entity ID.
 * - No guest or cross-user read/write/list access.
 * - Path convention: private/{entity_id}/{assetId}/{attachmentId}-{safeFileName}
 */
export const storage = defineStorage({
  name: 'billsafeVaultFiles',
  access: (allow) => ({
    'private/{entity_id}/*': [
      allow.entity('identity').to(['read', 'write', 'delete']),
    ],
  }),
});
