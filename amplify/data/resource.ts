import { type ClientSchema, a, defineData } from '@aws-amplify/backend';
import { deleteAccount } from '../functions/delete-account/resource';

/**
 * BillSafe Free-Tier Data Schema (AWS AppSync GraphQL + Amazon DynamoDB on-demand).
 *
 * Security & Cost Design:
 * - Strictly Cognito User Pool owner-only (`allow.owner()`). Zero guest/API-key access.
 * - No WebSocket subscriptions used by the Android client (avoids AppSync connection-minute billing).
 * - Epoch milliseconds (`updatedAtMs`, `deletedAtMs`) are stored as String to prevent 32-bit Int overflow.
 * - Payload JSON keeps sync schema aligned with Kotlin `@Serializable` models while minimizing AppSync/DynamoDB ops.
 */
const schema = a.schema({
  UserProfile: a
    .model({
      id: a.id().required(),
      owner: a.string(),
      schemaVersion: a.integer().required(),
      storageIdentityId: a.string(),
      inboundEmailToken: a.string(),
      profileJson: a.string().required(),
      usageProfileJson: a.string().required(),
      updatedAtMs: a.string().required(),
      version: a.integer().required(),
    })
    .identifier(['id'])
    .authorization((allow) => [allow.owner()]),

  Asset: a
    .model({
      id: a.id().required(),
      owner: a.string(),
      schemaVersion: a.integer().required(),
      updatedAtMs: a.string().required(),
      deletedAtMs: a.string(),
      version: a.integer().required(),
      payloadJson: a.string(),
    })
    .identifier(['id'])
    .secondaryIndexes((index) => [index('owner').name('byOwner')])
    .authorization((allow) => [allow.owner()]),

  Attachment: a
    .model({
      id: a.id().required(),
      owner: a.string(),
      schemaVersion: a.integer().required(),
      updatedAtMs: a.string().required(),
      deletedAtMs: a.string(),
      version: a.integer().required(),
      payloadJson: a.string(),
    })
    .identifier(['id'])
    .secondaryIndexes((index) => [index('owner').name('byOwner')])
    .authorization((allow) => [allow.owner()]),

  Lifecycle: a
    .model({
      id: a.id().required(),
      owner: a.string(),
      schemaVersion: a.integer().required(),
      updatedAtMs: a.string().required(),
      deletedAtMs: a.string(),
      version: a.integer().required(),
      payloadJson: a.string(),
    })
    .identifier(['id'])
    .secondaryIndexes((index) => [index('owner').name('byOwner')])
    .authorization((allow) => [allow.owner()]),

  Claim: a
    .model({
      id: a.id().required(),
      owner: a.string(),
      schemaVersion: a.integer().required(),
      updatedAtMs: a.string().required(),
      deletedAtMs: a.string(),
      version: a.integer().required(),
      payloadJson: a.string(),
    })
    .identifier(['id'])
    .secondaryIndexes((index) => [index('owner').name('byOwner')])
    .authorization((allow) => [allow.owner()]),

  AnalyzedProduct: a
    .model({
      id: a.id().required(),
      owner: a.string(),
      schemaVersion: a.integer().required(),
      updatedAtMs: a.string().required(),
      deletedAtMs: a.string(),
      version: a.integer().required(),
      payloadJson: a.string(),
    })
    .identifier(['id'])
    .secondaryIndexes((index) => [index('owner').name('byOwner')])
    .authorization((allow) => [allow.owner()]),

  InboundToken: a
    .model({
      token: a.string().required(),
      owner: a.string(),
      createdAtIso: a.string().required(),
    })
    .identifier(['token'])
    .authorization((allow) => [allow.owner().to(['create', 'read', 'delete'])]),

  DeleteAccountResponse: a.customType({
    deletedRecords: a.integer().required(),
    deletedFiles: a.integer().required(),
    deletedUser: a.boolean().required(),
  }),

  deleteAccountData: a
    .mutation()
    .arguments({
      identityId: a.string(),
    })
    .returns(a.ref('DeleteAccountResponse'))
    .authorization((allow) => [allow.authenticated()])
    .handler(a.handler.function(deleteAccount)),
});

export type Schema = ClientSchema<typeof schema>;

export const data = defineData({
  schema,
  authorizationModes: {
    defaultAuthorizationMode: 'userPool',
  },
});
