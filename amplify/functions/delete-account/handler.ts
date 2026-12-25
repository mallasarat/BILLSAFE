import {
  AdminDeleteUserCommand,
  CognitoIdentityProviderClient,
} from '@aws-sdk/client-cognito-identity-provider';
import { DynamoDBClient } from '@aws-sdk/client-dynamodb';
import {
  DeleteObjectsCommand,
  ListObjectsV2Command,
  S3Client,
} from '@aws-sdk/client-s3';
import {
  BatchWriteCommand,
  DeleteCommand,
  DynamoDBDocumentClient,
  GetCommand,
  QueryCommand,
} from '@aws-sdk/lib-dynamodb';

interface AppSyncIdentity {
  sub?: string;
  username?: string;
  claims?: Record<string, unknown>;
}

interface DeleteAccountEvent {
  arguments?: {
    identityId?: string | null;
  };
  identity?: AppSyncIdentity | null;
}

interface DeleteAccountResult {
  deletedRecords: number;
  deletedFiles: number;
  deletedUser: boolean;
}

const ddb = DynamoDBDocumentClient.from(new DynamoDBClient({}));
const s3 = new S3Client({});
const cognito = new CognitoIdentityProviderClient({});

function envVar(name: string): string {
  const val = process.env[name]?.trim();
  if (!val) {
    throw new Error(`Missing required environment variable: ${name}`);
  }
  return val;
}

async function deleteAllByOwner(tableName: string, ownerValue: string, indexName: string): Promise<number> {
  let deleted = 0;
  let lastEvaluatedKey: Record<string, unknown> | undefined;

  do {
    const page = await ddb.send(
      new QueryCommand({
        TableName: tableName,
        IndexName: indexName,
        KeyConditionExpression: '#owner = :owner',
        ExpressionAttributeNames: { '#owner': 'owner' },
        ExpressionAttributeValues: { ':owner': ownerValue },
        ProjectionExpression: 'id',
        ExclusiveStartKey: lastEvaluatedKey,
      })
    );

    const items = page.Items ?? [];
    for (let i = 0; i < items.length; i += 25) {
      const chunk = items.slice(i, i + 25);
      await ddb.send(
        new BatchWriteCommand({
          RequestItems: {
            [tableName]: chunk.map((item) => ({
              DeleteRequest: { Key: { id: item.id } },
            })),
          },
        })
      );
      deleted += chunk.length;
    }

    lastEvaluatedKey = page.LastEvaluatedKey as Record<string, unknown> | undefined;
  } while (lastEvaluatedKey);

  return deleted;
}

async function deleteS3Prefix(bucket: string, prefix: string): Promise<number> {
  let deleted = 0;
  let continuationToken: string | undefined;

  do {
    const list = await s3.send(
      new ListObjectsV2Command({
        Bucket: bucket,
        Prefix: prefix,
        ContinuationToken: continuationToken,
      })
    );

    const keys = (list.Contents ?? [])
      .map((obj) => obj.Key)
      .filter((key): key is string => Boolean(key));

    for (let i = 0; i < keys.length; i += 1000) {
      const batch = keys.slice(i, i + 1000);
      await s3.send(
        new DeleteObjectsCommand({
          Bucket: bucket,
          Delete: { Objects: batch.map((Key) => ({ Key })) },
        })
      );
      deleted += batch.length;
    }

    continuationToken = list.IsTruncated ? list.NextContinuationToken : undefined;
  } while (continuationToken);

  return deleted;
}

export const handler = async (event: DeleteAccountEvent): Promise<DeleteAccountResult> => {
  const sub = event.identity?.sub;
  const username = event.identity?.username ?? sub;
  if (!sub || !username) {
    throw new Error('Unauthorized: missing Cognito user identity.');
  }

  // Amplify owner auth stores "<sub >:: <username>" or "<sub>" depending on token configuration.
  const ownerCandidates = Array.from(new Set([sub, `${sub}::${username}`]));
  const bucket = envVar('VAULT_BUCKET_NAME');
  const userPoolId = envVar('USER_POOL_ID');
  const profileTable = envVar('TABLE_USER_PROFILE');
  const inboundTokenTable = envVar('TABLE_INBOUND_TOKEN');
  const recordTables = [
    envVar('TABLE_ASSET'),
    envVar('TABLE_ATTACHMENT'),
    envVar('TABLE_LIFECYCLE'),
    envVar('TABLE_CLAIM'),
    envVar('TABLE_ANALYZED_PRODUCT'),
  ];
  const ownerIndexName = process.env.OWNER_INDEX_NAME?.trim() || 'byOwner';

  let deletedRecords = 0;
  let inboundEmailToken: string | undefined;
  let storedIdentityId: string | undefined;

  // 1. Read user profile to release any inbound email token and find verified S3 identityId.
  const profileRes = await ddb.send(
    new GetCommand({
      TableName: profileTable,
      Key: { id: sub },
    })
  );
  if (profileRes.Item) {
    if (typeof profileRes.Item.inboundEmailToken === 'string' && profileRes.Item.inboundEmailToken.trim()) {
      inboundEmailToken = profileRes.Item.inboundEmailToken.trim();
    }
    if (typeof profileRes.Item.storageIdentityId === 'string' && profileRes.Item.storageIdentityId.trim()) {
      storedIdentityId = profileRes.Item.storageIdentityId.trim();
    }
  }

  // 2. Delete all user-owned record items across v2 tables.
  for (const tableName of recordTables) {
    for (const ownerVal of ownerCandidates) {
      deletedRecords += await deleteAllByOwner(tableName, ownerVal, ownerIndexName);
    }
  }

  // 3. Delete inbound email token if owned by this user.
  if (inboundEmailToken) {
    const tokenRes = await ddb.send(
      new GetCommand({
        TableName: inboundTokenTable,
        Key: { token: inboundEmailToken },
      })
    );
    const tokenOwner = typeof tokenRes.Item?.owner === 'string' ? tokenRes.Item.owner : '';
    if (tokenRes.Item && ownerCandidates.includes(tokenOwner)) {
      await ddb.send(
        new DeleteCommand({
          TableName: inboundTokenTable,
          Key: { token: inboundEmailToken },
        })
      );
      deletedRecords += 1;
    }
  }

  // 4. Delete user profile record.
  if (profileRes.Item) {
    await ddb.send(
      new DeleteCommand({
        TableName: profileTable,
        Key: { id: sub },
      })
    );
    deletedRecords += 1;
  }

  // 5. Delete private S3 files ONLY for the identityId bound to this user profile
  // (never trust an unverified client-supplied identityId).
  let deletedFiles = 0;
  if (storedIdentityId && /^[a-z0-9-]+:[0-9a-f-]+$/i.test(storedIdentityId)) {
    deletedFiles = await deleteS3Prefix(bucket, `private/${storedIdentityId}/`);
  }

  // 6. Delete Cognito user account last so retries remain authenticated on transient failure.
  await cognito.send(
    new AdminDeleteUserCommand({
      UserPoolId: userPoolId,
      Username: username,
    })
  );

  return {
    deletedRecords,
    deletedFiles,
    deletedUser: true,
  };
};
