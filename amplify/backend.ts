import { defineBackend } from '@aws-amplify/backend';
import { PolicyStatement } from 'aws-cdk-lib/aws-iam';
import { auth } from './auth/resource';
import { data } from './data/resource';
import { deleteAccount } from './functions/delete-account/resource';
import { storage } from './storage/resource';

const backend = defineBackend({
  auth,
  data,
  storage,
  deleteAccount,
});

const tables = backend.data.resources.tables;
const bucket = backend.storage.resources.bucket;
const userPool = backend.auth.resources.userPool;

// Pass table/bucket/user-pool identifiers to the account deletion Lambda.
backend.deleteAccount.addEnvironment('VAULT_BUCKET_NAME', bucket.bucketName);
backend.deleteAccount.addEnvironment('USER_POOL_ID', userPool.userPoolId);
backend.deleteAccount.addEnvironment('OWNER_INDEX_NAME', 'byOwner');
backend.deleteAccount.addEnvironment('TABLE_USER_PROFILE', tables.UserProfile.tableName);
backend.deleteAccount.addEnvironment('TABLE_INBOUND_TOKEN', tables.InboundToken.tableName);
backend.deleteAccount.addEnvironment('TABLE_ASSET', tables.Asset.tableName);
backend.deleteAccount.addEnvironment('TABLE_ATTACHMENT', tables.Attachment.tableName);
backend.deleteAccount.addEnvironment('TABLE_LIFECYCLE', tables.Lifecycle.tableName);
backend.deleteAccount.addEnvironment('TABLE_CLAIM', tables.Claim.tableName);
backend.deleteAccount.addEnvironment('TABLE_ANALYZED_PRODUCT', tables.AnalyzedProduct.tableName);

// Least-privilege IAM permissions for account deletion.
bucket.grantRead(backend.deleteAccount.resources.lambda);
bucket.grantDelete(backend.deleteAccount.resources.lambda);

for (const table of [
  tables.UserProfile,
  tables.InboundToken,
  tables.Asset,
  tables.Attachment,
  tables.Lifecycle,
  tables.Claim,
  tables.AnalyzedProduct,
]) {
  table.grantReadData(backend.deleteAccount.resources.lambda);
  table.grantWriteData(backend.deleteAccount.resources.lambda);
}

backend.deleteAccount.resources.lambda.addToRolePolicy(
  new PolicyStatement({
    actions: ['cognito-idp:AdminDeleteUser'],
    resources: [userPool.userPoolArn],
  })
);
