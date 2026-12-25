import { defineAuth } from '@aws-amplify/backend';

/**
 * BillSafe Free-Tier Auth (Amazon Cognito).
 * - Email/password ONLY so the app stays within Cognito's indefinite 10,000 MAU/mo free tier.
 * - Phone SMS OTP is intentionally disabled (India SMS requires DLT + per-SMS charges).
 * - No paid Threat Protection / Plus add-ons.
 */
export const auth = defineAuth({
  loginWith: {
    email: {
      verificationEmailSubject: 'Your BillSafe verification code',
      verificationEmailStyle: 'CODE',
    },
  },
  accountRecovery: 'EMAIL_ONLY',
});
