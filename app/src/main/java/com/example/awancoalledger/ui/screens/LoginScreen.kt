package com.example.awancoalledger.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.awancoalledger.ui.components.*

import com.example.awancoalledger.ui.theme.*
import com.example.awancoalledger.viewmodel.features.AuthViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginDialog(
    viewModel: AuthViewModel,
    onDismiss: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onAuthSuccess: (Boolean) -> Unit
) {
    var isSignUp by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var fullName by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var pastedLink by remember { mutableStateOf("") }

    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val fieldContainer =
        if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.045f)
    val trackColor =
        if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f)
    val activeSegmentBg = if (isDark) Color(0xFF3A3A3C) else Color.White
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val isAnonymous by viewModel.isAnonymous.collectAsState(initial = true)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun submit() {
        val trimmedEmail = email.trim()
        val trimmedName = fullName.trim()
        if (isSignUp && trimmedName.isEmpty() && !isAnonymous) {
            error = "Please enter your full name."
            infoMessage = null
            return
        }
        if (trimmedEmail.isEmpty() || !android.util.Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()) {
            error = "Please enter a valid email address."
            infoMessage = null
            return
        }
        if (password.isEmpty()) {
            error = "Please enter your password."
            infoMessage = null
            return
        }
        if (isSignUp && password.length < 6) {
            error = "Password must be at least 6 characters."
            infoMessage = null
            return
        }

        focusManager.clearFocus()
        isLoading = true
        error = null
        infoMessage = null
        if (isAnonymous) {
            val credential = com.google.firebase.auth.EmailAuthProvider.getCredential(trimmedEmail, password)
            viewModel.linkAccount(credential) { success, msg ->
                isLoading = false
                if (success) {
                    onDismiss()
                    onAuthSuccess(true)
                } else if (msg == "COLLISION") {
                    onDismiss()
                } else {
                    error = msg
                }
            }
        } else if (isSignUp) {
            viewModel.signUpWithEmail(trimmedEmail, password, trimmedName) { success, isNewUser, msg ->
                isLoading = false
                if (success) {
                    onDismiss()
                    onAuthSuccess(isNewUser)
                } else if (msg == "VERIFICATION_REQUIRED") {
                    infoMessage = "Account created. Check your email to verify before signing in."
                    isSignUp = false
                    password = ""
                } else {
                    error = msg
                }
            }
        } else {
            viewModel.signInWithEmail(trimmedEmail, password) { success, isNewUser, msg ->
                isLoading = false
                if (success) {
                    onDismiss()
                    onAuthSuccess(isNewUser)
                } else {
                    error = msg
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.onSurfaceVariant.copy(alpha = 0.28f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar with close button
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = onDismiss,
                    shape = CircleShape,
                    color = fieldContainer,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Icon badge
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Cloud,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = if (isSignUp) "Create Account" else "Sign In",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isSignUp) {
                    "Back up your ledger and access it on any device."
                } else {
                    "Keep your records backed up and synced across devices."
                },
                fontSize = 14.sp,
                lineHeight = 19.sp,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Mode switcher (iOS segmented control)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(trackColor)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                listOf(false to "Sign In", true to "Create Account").forEach { (signUpTab, label) ->
                    val selected = isSignUp == signUpTab
                    val bgColor by animateColorAsState(
                        targetValue = if (selected) activeSegmentBg else Color.Transparent,
                        label = "authTabBg"
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (selected) colors.onSurface else colors.onSurfaceVariant,
                        label = "authTabText"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(bgColor)
                            .clickable(enabled = !isLoading) {
                                isSignUp = signUpTab
                                error = null
                                infoMessage = null
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Form fields
            AnimatedVisibility(visible = isSignUp) {
                Column {
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it; error = null },
                        placeholder = { Text("Full name", color = colors.onSurfaceVariant) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Person,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = fieldContainer,
                            unfocusedContainerColor = fieldContainer,
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = Color.Transparent,
                            cursorColor = colors.primary
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it; error = null },
                placeholder = { Text("Email address", color = colors.onSurfaceVariant) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Email,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = fieldContainer,
                    unfocusedContainerColor = fieldContainer,
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = Color.Transparent,
                    cursorColor = colors.primary
                )
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it; error = null },
                placeholder = { Text("Password", color = colors.onSurfaceVariant) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (passwordVisible) "Hide password" else "Show password",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { if (!isLoading) submit() }),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = fieldContainer,
                    unfocusedContainerColor = fieldContainer,
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = Color.Transparent,
                    cursorColor = colors.primary
                )
            )

            // Info banner
            infoMessage?.let { msg ->
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SuccessGreen.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = SuccessGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = msg,
                        color = colors.onSurface,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Error banner + email verification recovery
            error?.let { msg ->
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ErrorRed.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = ErrorRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = msg,
                        color = ErrorRed,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (msg == "Please verify your email address. Check your inbox for the link.") {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = fieldContainer
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TextButton(
                                onClick = {
                                    if (isLoading) return@TextButton
                                    isLoading = true
                                    error = null
                                    viewModel.resendVerificationEmail(email.trim(), password) { success, resendMsg ->
                                        isLoading = false
                                        if (success) {
                                            infoMessage = "A new verification link has been sent to your inbox."
                                        } else {
                                            error = resendMsg ?: "Failed to resend verification email."
                                        }
                                    }
                                }
                            ) {
                                Text(
                                    text = "Resend Verification Email",
                                    color = colors.primary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "Browser not opening the link? Paste it below:",
                                color = colors.onSurfaceVariant,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = pastedLink,
                                onValueChange = { pastedLink = it },
                                placeholder = { Text("https://...", fontSize = 13.sp, color = colors.onSurfaceVariant) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = colors.surface,
                                    unfocusedContainerColor = colors.surface,
                                    focusedBorderColor = colors.primary,
                                    unfocusedBorderColor = Color.Transparent
                                )
                            )
                            if (pastedLink.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        val oobCode = runCatching {
                                            android.net.Uri.parse(pastedLink.trim()).getQueryParameter("oobCode")
                                        }.getOrNull()

                                        if (oobCode != null) {
                                            isLoading = true
                                            error = null
                                            viewModel.applyActionCode(oobCode) { success, verifyMsg ->
                                                isLoading = false
                                                if (success) {
                                                    infoMessage = "Email verified. You can sign in now."
                                                    pastedLink = ""
                                                } else {
                                                    error = verifyMsg ?: "Verification failed."
                                                }
                                            }
                                        } else {
                                            error = "Invalid link format. Copy the entire verification link."
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().height(42.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SuccessGreen,
                                        contentColor = Color.White
                                    )
                                ) {
                                    Text("Verify In-App", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Primary Submit Button
            Button(
                onClick = ::submit,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = Color.White
                ),
                enabled = !isLoading
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = if (isSignUp) "Create Account" else "Sign In",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Divider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = colors.outlineVariant.copy(alpha = 0.4f)
                )
                Text(
                    text = "or",
                    modifier = Modifier.padding(horizontal = 12.dp),
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = colors.outlineVariant.copy(alpha = 0.4f)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Google Sign-In Button
            Surface(
                onClick = onGoogleSignIn,
                enabled = !isLoading,
                shape = RoundedCornerShape(14.dp),
                color = fieldContainer,
                border = BorderStroke(0.5.dp, colors.outlineVariant.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccountCircle,
                        contentDescription = null,
                        tint = colors.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Continue with Google",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}



@Composable
fun LoginConfirmationDialog(
    isNewUser: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accent = if (isNewUser) colors.primary else iOSOrange

    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = colors.surface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isNewUser) Icons.Outlined.CloudUpload else Icons.Outlined.CloudDownload,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = if (isNewUser) "Enable Cloud Sync" else "Existing Data Found",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                color = colors.onSurface
            )
        },
        text = {
            Text(
                text = if (isNewUser) {
                    "We'll securely link and upload your current offline ledger to the cloud."
                } else {
                    "This will restore your cloud backup. Any guest data on this device will be replaced, and a restart will be required to load the new data."
                },
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                color = colors.onSurfaceVariant,
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = if (isNewUser) "Sync Now" else "Restore Data",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Cancel",
                    color = colors.primary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    )
}
