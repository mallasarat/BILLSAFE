import { defineFunction } from '@aws-amplify/backend';

/**
 * Authenticated Lambda that permanently deletes the caller's BillSafe cloud records,
 * private S3 files, inbound email token, and Cognito user account.
 */
export const deleteAccount = defineFunction({
  name: 'delete-account',
  entry: './handler.ts',
  runtime: 22,
  timeoutSeconds: 60,
  memoryMB: 256,
});
