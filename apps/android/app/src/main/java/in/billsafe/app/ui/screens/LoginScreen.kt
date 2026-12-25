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
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import `in`.billsafe.app.data.CloudConfigUiState
import `in`.billsafe.app.data.FirebaseSyncClient
import `in`.billsafe.app.ui.components.BillSafeMark
import `in`.billsafe.app.ui.components.GlassGlowBackdrop
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.theme.BillSafeColors
import `in`.billsafe.app.ui.theme.SpaceGroteskFontFamily

@Composable
fun LoginScreen(
    cloudConfig: CloudConfigUiState,
    pendingPhoneNumber: String?,
    onSignIn: (email: String, password: String) -> Unit,
    onSignUp: (email: String, password: String) -> Unit,
    onSignInWithGoogle: () -> Unit,
    onSendPhoneOtp: (phone: String) -> Unit,
    onVerifyPhoneOtp: (smsCode: String) -> Unit,
    onClearPhoneOtp: () -> Unit,
    onResetPassword: (email: String) -> Unit
) {
    var isSignUpMode by remember { mutableStateOf(false) }
    var identifier by remember(cloudConfig.userIdentifier) {
        mutableStateOf(cloudConfig.userIdentifier.orEmpty())
    }
    var password by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current

    val looksLikePhone = remember(identifier) {
        val t = identifier.trim()
        t.isNotEmpty() && !t.contains("@") && t.any { it.isDigit() } && t.all { it.isDigit() || it in "+- ()" }
    }

    val submit: () -> Unit = {
        focusManager.clearFocus()
        val trimmed = identifier.trim()
        val validEmail = trimmed.contains("@") && trimmed.contains(".")
        val validPhone = FirebaseSyncClient.isPhoneIdentifier(trimmed)
        when {
            pendingPhoneNumber != null -> {
                if (otpCode.trim().length < 6) {
                    localError = "Enter the 6-digit SMS code sent to $pendingPhoneNumber."
                } else {
                    localError = null
                    onVerifyPhoneOtp(otpCode.trim())
                }
            }
            validPhone -> {
                localError = null
                otpCode = ""
                onSendPhoneOtp(trimmed)
            }
            !validEmail -> {
                localError = "Enter a valid email address or 10-digit phone number."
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
                text = "Scan receipts, track warranty deadlines, and keep everything backed up.",
                style = MaterialTheme.typography.bodyMedium,
                color = BillSafeColors.InkMuted
            )
        }

        // Clean Hairline Auth Form (open & airy, minimal border)
        Column(modifier = Modifier.fillMaxWidth()) {
            // Underline 2-column tab bar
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

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = identifier,
                    onValueChange = {
                        identifier = it
                        localError = null
                    },
                    label = { Text("Email or phone") },
                    placeholder = { Text("you@example.com or 9876543210") },
                    leadingIcon = {
                        Icon(
                            if (looksLikePhone) Icons.Rounded.PhoneAndroid else Icons.Rounded.AlternateEmail,
                            contentDescription = null,
                            tint = BillSafeColors.InkSubtle,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    supportingText = if (looksLikePhone) {
                        {
                            Text(
                                "SMS OTP → ${FirebaseSyncClient.normalizePhoneE164(identifier)}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.5.sp,
                                color = BillSafeColors.EmeraldDeep
                            )
                        }
                    } else null,
                    enabled = pendingPhoneNumber == null,
                    singleLine = true,
                    shape = RoundedCornerShape(3.dp),
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = if (looksLikePhone) ImeAction.Done else ImeAction.Next
                    ),
                    keyboardActions = if (looksLikePhone) KeyboardActions(onDone = { submit() }) else KeyboardActions.Default,
                    modifier = Modifier.fillMaxWidth()
                )

                if (pendingPhoneNumber != null) {
                    OutlinedTextField(
                        value = otpCode,
                        onValueChange = {
                            otpCode = it.filter { ch -> ch.isDigit() }.take(6)
                            localError = null
                        },
                        label = { Text("SMS verification code") },
                        placeholder = { Text("6-digit OTP") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = BillSafeColors.InkSubtle, modifier = Modifier.size(18.dp))
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(3.dp),
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(
                            onClick = {
                                otpCode = ""
                                localError = null
                                onClearPhoneOtp()
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Text(
                                "CHANGE NUMBER",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.7.sp,
                                color = BillSafeColors.SignalRed
                            )
                        }
                    }
                } else if (!looksLikePhone) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            localError = null
                        },
                        label = { Text(if (isSignUpMode) "Create password" else "Password") },
                        placeholder = { Text("Minimum 6 characters") },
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
                                    if (trimmed.contains("@")) {
                                        localError = null
                                        onResetPassword(trimmed)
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
                        txt.contains("enable phone", ignoreCase = true) ||
                        txt.contains("could not", ignoreCase = true) ||
                        txt.contains("badly formatted", ignoreCase = true)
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
                    enabled = !cloudConfig.isSyncing,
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
                                pendingPhoneNumber != null -> "Verifying OTP…"
                                looksLikePhone -> "Sending OTP…"
                                isSignUpMode -> "Creating account…"
                                else -> "Signing in…"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = BillSafeColors.Ink
                        )
                    } else {
                        Text(
                            text = when {
                                pendingPhoneNumber != null -> "Verify & Sign In"
                                looksLikePhone -> "Send SMS OTP"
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

                if (pendingPhoneNumber == null) {
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(BillSafeColors.LineSoft)
                    )
                    Spacer(Modifier.height(4.dp))
                    PopButton(
                        onClick = {
                            focusManager.clearFocus()
                            localError = null
                            onSignInWithGoogle()
                        },
                        containerColor = Color.White,
                        contentColor = BillSafeColors.Ink,
                        enabled = !cloudConfig.isSyncing,
                        cornerRadius = 10.dp,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 13.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Continue with Google",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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
