package `in`.billsafe.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.data.AmplifySyncClient
import `in`.billsafe.app.data.CloudConfigUiState
import `in`.billsafe.app.ui.components.BillSafeMark
import `in`.billsafe.app.ui.components.GlassGlowBackdrop
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.theme.BillSafeColors
import `in`.billsafe.app.ui.theme.SpaceGroteskFontFamily

@Composable
fun LoginScreen(
    cloudConfig: CloudConfigUiState,
    pendingConfirmEmail: String?,
    pendingResetEmail: String?,
    onSignIn: (email: String, password: String) -> Unit,
    onSignUp: (email: String, password: String) -> Unit,
    onConfirmSignUp: (code: String) -> Unit,
    onResendSignUpCode: () -> Unit,
    onRequestPasswordReset: (email: String) -> Unit,
    onConfirmPasswordReset: (code: String, newPassword: String) -> Unit,
    onClearPendingAuth: () -> Unit,
    onContinueOffline: () -> Unit
) {
    var isSignUpMode by remember { mutableStateOf(false) }
    var identifier by remember(cloudConfig.userIdentifier, pendingConfirmEmail, pendingResetEmail) {
        mutableStateOf(pendingConfirmEmail ?: pendingResetEmail ?: cloudConfig.userIdentifier.orEmpty())
    }
    var password by remember { mutableStateOf("") }
    var verificationCode by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current

    val isConfirmingSignUp = !pendingConfirmEmail.isNullOrBlank()
    val isConfirmingReset = !pendingResetEmail.isNullOrBlank()

    val submit: () -> Unit = {
        focusManager.clearFocus()
        val trimmed = identifier.trim()
        val validEmail = trimmed.contains("@") && trimmed.contains(".")
        when {
            isConfirmingSignUp -> {
                if (verificationCode.trim().length < 6) {
                    localError = "Enter the 6-digit verification code sent to $pendingConfirmEmail."
                } else {
                    localError = null
                    onConfirmSignUp(verificationCode.trim())
                }
            }
            isConfirmingReset -> {
                when {
                    verificationCode.trim().length < 6 ->
                        localError = "Enter the 6-digit reset code sent to $pendingResetEmail."
                    newPassword.length < 8 ->
                        localError = "New password must be at least 8 characters."
                    else -> {
                        localError = null
                        onConfirmPasswordReset(verificationCode.trim(), newPassword)
                    }
                }
            }
            AmplifySyncClient.isPhoneIdentifier(trimmed) -> {
                localError = "Phone OTP is disabled on the free tier. Please sign in with your email address."
            }
            !validEmail -> {
                localError = "Enter a valid email address."
            }
            password.length < 8 && isSignUpMode -> {
                localError = "Use at least 8 characters (upper, lower, number & symbol)."
            }
            password.length < 6 -> {
                localError = "Password must be at least 6 characters."
            }
            else -> {
                localError = null
                if (isSignUpMode) onSignUp(trimmed, password)
                else onSignIn(trimmed, password)
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Color.White,
        unfocusedContainerColor = Color.White,
        focusedBorderColor = BillSafeColors.Ink,
        unfocusedBorderColor = BillSafeColors.ControlBorder,
        focusedLabelColor = BillSafeColors.Ink,
        unfocusedLabelColor = BillSafeColors.InkMuted,
        cursorColor = BillSafeColors.Ink
    )

    Box(modifier = Modifier.fillMaxSize()) {
        GlassGlowBackdrop(modifier = Modifier.fillMaxSize())
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp)
        ) {
            // Light Glass Editorial Header
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BillSafeMark(size = 32.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "BILLSAFE",
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp,
                            color = BillSafeColors.Ink
                        )
                        Box(
                            modifier = Modifier
                                .padding(start = 3.dp, top = 6.dp)
                                .size(5.dp)
                                .background(BillSafeColors.Emerald)
                        )
                    }
                    Text(
                        text = "IN / 2026",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.sp,
                        color = BillSafeColors.InkSubtle
                    )
                }
                Spacer(Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(BillSafeColors.LineSoft)
                )
                Spacer(Modifier.height(26.dp))
                Text(
                    text = "Every bill.\nEvery warranty.\nAlways safe.",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 34.sp,
                        lineHeight = 38.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1.1).sp
                    ),
                    color = BillSafeColors.Ink
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Scan receipts, track warranty deadlines, and back up privately with AWS Amplify.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = BillSafeColors.InkMuted
                )
            }

            if (!cloudConfig.cloudConfigured) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(BillSafeColors.EmeraldSoft)
                        .border(1.dp, BillSafeColors.EmeraldBorder, RoundedCornerShape(6.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "Cloud sync isn't configured yet (missing amplify_outputs.json). You can continue offline on this phone until you deploy amplify/.",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = BillSafeColors.EmeraldDeep
                    )
                }
            }

            // Clean Hairline Auth Form
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!isConfirmingSignUp && !isConfirmingReset) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        AuthModeTab(
                            label = "SIGN IN",
                            selected = !isSignUpMode,
                            onClick = {
                                isSignUpMode = false
                                localError = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                        AuthModeTab(
                            label = "CREATE ACCOUNT",
                            selected = isSignUpMode,
                            onClick = {
                                isSignUpMode = true
                                localError = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(BillSafeColors.LineSoft)
                    )
                    Spacer(Modifier.height(20.dp))
                }

                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = identifier,
                        onValueChange = {
                            identifier = it
                            localError = null
                        },
                        label = { Text("Email address") },
                        placeholder = { Text("you@example.com") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.AlternateEmail,
                                contentDescription = null,
                                tint = BillSafeColors.InkSubtle,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        enabled = !isConfirmingSignUp && !isConfirmingReset,
                        singleLine = true,
                        shape = RoundedCornerShape(3.dp),
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (isConfirmingSignUp || isConfirmingReset) {
                        OutlinedTextField(
                            value = verificationCode,
                            onValueChange = {
                                verificationCode = it.filter { ch -> ch.isDigit() }.take(6)
                                localError = null
                            },
                            label = { Text(if (isConfirmingReset) "Reset code" else "Email verification code") },
                            placeholder = { Text("6-digit code") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = BillSafeColors.InkSubtle, modifier = Modifier.size(18.dp))
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(3.dp),
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = if (isConfirmingReset) ImeAction.Next else ImeAction.Done
                            ),
                            keyboardActions = if (isConfirmingReset) KeyboardActions.Default else KeyboardActions(onDone = { submit() }),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (isConfirmingReset) {
                            OutlinedTextField(
                                value = newPassword,
                                onValueChange = {
                                    newPassword = it
                                    localError = null
                                },
                                label = { Text("New password") },
                                placeholder = { Text("8+ chars with upper, lower, number, symbol") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = BillSafeColors.InkSubtle, modifier = Modifier.size(18.dp))
                                },
                                trailingIcon = {
                                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                        Icon(
                                            if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                            tint = BillSafeColors.InkSubtle,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                singleLine = true,
                                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                shape = RoundedCornerShape(3.dp),
                                colors = fieldColors,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { submit() }),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (isConfirmingSignUp) {
                                TextButton(
                                    onClick = onResendSignUpCode,
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        "RESEND CODE",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.7.sp,
                                        color = BillSafeColors.EmeraldDeep
                                    )
                                }
                            } else {
                                Spacer(Modifier.width(1.dp))
                            }
                            TextButton(
                                onClick = {
                                    verificationCode = ""
                                    newPassword = ""
                                    localError = null
                                    onClearPendingAuth()
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    if (isConfirmingReset) "CANCEL" else "CHANGE EMAIL",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.7.sp,
                                    color = BillSafeColors.SignalRed
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                localError = null
                            },
                            label = { Text(if (isSignUpMode) "Create password" else "Password") },
                            placeholder = { Text(if (isSignUpMode) "8+ chars (upper, lower, number, symbol)" else "Your password") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = BillSafeColors.InkSubtle, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                        tint = BillSafeColors.InkSubtle,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            singleLine = true,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            shape = RoundedCornerShape(3.dp),
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (!isSignUpMode) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(
                                    onClick = {
                                        focusManager.clearFocus()
                                        val trimmed = identifier.trim()
                                        if (trimmed.contains("@") && trimmed.contains(".")) {
                                            localError = null
                                            onRequestPasswordReset(trimmed)
                                        } else {
                                            localError = "Enter your email address first to reset your password."
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        "FORGOT PASSWORD?",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.7.sp,
                                        color = BillSafeColors.InkMuted
                                    )
                                }
                            }
                        }
                    }

                    val bannerText = localError ?: cloudConfig.syncStatusMessage
                        ?.takeIf { it.isNotBlank() && it != "Signed out" && !it.startsWith("Synced") }
                    AnimatedVisibility(
                        visible = !bannerText.isNullOrBlank(),
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        val txt = bannerText.orEmpty()
                        val isError = localError != null ||
                            txt.contains("fail", ignoreCase = true) ||
                            txt.contains("incorrect", ignoreCase = true) ||
                            txt.contains("invalid", ignoreCase = true) ||
                            txt.contains("already exists", ignoreCase = true) ||
                            txt.contains("password must", ignoreCase = true) ||
                            txt.contains("error", ignoreCase = true) ||
                            txt.contains("expired", ignoreCase = true) ||
                            txt.contains("not configured", ignoreCase = true) ||
                            txt.contains("could not", ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (isError) BillSafeColors.SignalRedSoft else BillSafeColors.EmeraldSoft)
                                .border(
                                    1.dp,
                                    if (isError) BillSafeColors.SignalRedBorder else BillSafeColors.EmeraldBorder,
                                    RoundedCornerShape(3.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = txt,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = if (isError) BillSafeColors.SignalRed else BillSafeColors.EmeraldDeep
                            )
                        }
                    }

                    Spacer(Modifier.height(2.dp))

                    PopButton(
                        onClick = submit,
                        containerColor = BillSafeColors.Primary,
                        contentColor = BillSafeColors.Ink,
                        enabled = !cloudConfig.isSyncing && cloudConfig.cloudConfigured,
                        cornerRadius = 10.dp,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (cloudConfig.isSyncing) {
                            CircularProgressIndicator(
                                color = BillSafeColors.Ink,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                when {
                                    isConfirmingSignUp -> "Verifying…"
                                    isConfirmingReset -> "Updating password…"
                                    isSignUpMode -> "Creating account…"
                                    else -> "Signing in…"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = BillSafeColors.Ink
                            )
                        } else {
                            Text(
                                text = when {
                                    isConfirmingSignUp -> "Verify & Sign In"
                                    isConfirmingReset -> "Update Password"
                                    isSignUpMode -> "Create Account"
                                    else -> "Sign In"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = BillSafeColors.Ink
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = BillSafeColors.Ink,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    if (!cloudConfig.cloudConfigured) {
                        OutlinedButton(
                            onClick = onContinueOffline,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 13.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Continue offline (local vault)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = BillSafeColors.Ink
                            )
                        }
                    }
                }
            }

            // Subtle Footer Note
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = BillSafeColors.InkSubtle,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Your bills are private and encrypted in transit.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BillSafeColors.InkMuted
                )
            }
        }
    }
}

@Composable
private fun AuthModeTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            letterSpacing = 0.8.sp,
            color = if (selected) BillSafeColors.Ink else BillSafeColors.InkSubtle,
            modifier = Modifier.padding(vertical = 12.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (selected) BillSafeColors.Ink else Color.Transparent)
        )
    }
}
