package com.dawainnovation.lens.feature.auth

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.ui.components.DawaAssetImage
import com.dawainnovation.lens.ui.components.DawaDialogTone
import com.dawainnovation.lens.ui.components.DawaEditorialDialog
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialIconActionButton
import com.dawainnovation.lens.ui.components.EditorialPillButton
import com.dawainnovation.lens.ui.components.EditorialSegmentRail
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme

@Composable
fun AuthScreen(
    viewModel: AuthViewModel,
    onAuthenticated: (needsOnboarding: Boolean) -> Unit,
    onContinueLocal: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val prefs by viewModel.prefsFlow.collectAsState()
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val context = LocalContext.current
    var dismissedErrorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.bannerMessage) {
        if (state.bannerMessage != dismissedErrorMessage) {
            dismissedErrorMessage = null
        }
    }

    if (state.isErrorBanner && !state.bannerMessage.isNullOrBlank() && state.bannerMessage != dismissedErrorMessage) {
        DawaEditorialDialog(
            onDismissRequest = { dismissedErrorMessage = state.bannerMessage },
            tone = DawaDialogTone.ERROR,
            eyebrow = "AUTHENTICATION",
            eyebrowIndex = "SYS",
            icon = DawaIcons.ShieldAlert,
            title = if (state.switchToSignupPrompt) "Account Not Found" else "Authentication Error",
            message = state.bannerMessage,
            confirmLabel = if (state.switchToSignupPrompt) "Create Account" else "Try Again",
            onConfirm = {
                dismissedErrorMessage = state.bannerMessage
                if (state.switchToSignupPrompt) {
                    viewModel.setIsLogin(false)
                }
            },
            dismissLabel = if (state.switchToSignupPrompt) "Cancel" else null,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Brand Header matching AuthPage.tsx
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.secondary)
                            .border(1.dp, palette.border.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
                            .padding(7.dp),
                    ) {
                        DawaAssetImage(
                            assetPath = "images/logo.webp",
                            contentDescription = "Dawa Lens",
                            placeholderColor = null,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column {
                        Text("Dawa Lens", style = typo.body.copy(fontSize = 17.sp, color = palette.foreground))
                        Text("CLINICAL SUITE", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.mutedForeground))
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(DawaIcons.ShieldDone, contentDescription = null, tint = palette.success, modifier = Modifier.size(13.dp))
                    Text("ENCRYPTED", style = typo.monoEyebrow.copy(fontSize = 9.sp, color = palette.success))
                }
            }
            HorizontalDivider(color = palette.border.copy(alpha = 0.7f))

            // Alert Banner
            if (!state.bannerMessage.isNullOrBlank()) {
                val tone = if (state.isErrorBanner) palette.destructive else palette.primary
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = tone.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, tone.copy(alpha = 0.30f)),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = state.bannerMessage.orEmpty(),
                            style = typo.caption.copy(color = palette.foreground, fontSize = 13.sp),
                        )
                        if (state.switchToSignupPrompt) {
                            TextButton(
                                onClick = { viewModel.setIsLogin(false) },
                                contentPadding = PaddingValues(0.dp),
                            ) {
                                Text("Switch to Create Account →", color = palette.primary)
                            }
                        }
                    }
                }
            }

            when (state.stage) {
                AuthStage.FORM -> {
                    EditorialSegmentRail(
                        options = listOf("Sign In", "Create Account"),
                        selectedIndex = if (state.isLogin) 0 else 1,
                        onSelect = { viewModel.setIsLogin(it == 0) },
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        EditorialEyebrow(
                            index = if (state.isLogin) "01" else "02",
                            label = if (state.isLogin) "Member Access" else "New Clinical Profile",
                            dotColor = palette.primary,
                        )
                        Text(
                            text = buildAnnotatedString {
                                append(if (state.isLogin) "Welcome " else "Begin your ")
                                withStyle(
                                    SpanStyle(
                                        fontFamily = typo.serifAccent.fontFamily,
                                        fontStyle = typo.serifAccent.fontStyle,
                                        color = palette.mutedForeground,
                                    )
                                ) {
                                    append(if (state.isLogin) "back." else "care lens.")
                                }
                            },
                            style = typo.displayLarge.copy(fontSize = 32.sp, color = palette.foreground),
                        )
                        Text(
                            text = if (state.isLogin) {
                                "Sign in to access your active cabinet, reminders, and safety alerts."
                            } else {
                                "Create a private account to track prescriptions and family schedules."
                            },
                            style = typo.body.copy(fontSize = 14.sp, color = palette.mutedForeground),
                        )
                    }

                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.card,
                        unfocusedContainerColor = palette.secondary.copy(alpha = 0.6f),
                        focusedBorderColor = palette.primary,
                        unfocusedBorderColor = palette.border,
                    )

                    if (!state.isLogin) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("FULL NAME", style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground))
                            OutlinedTextField(
                                value = state.name,
                                onValueChange = viewModel::onNameChange,
                                placeholder = { Text("e.g. Sarah Nakato") },
                                leadingIcon = { Icon(DawaIcons.User, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                singleLine = true,
                                shape = DawaShapes.inputField,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("EMAIL ADDRESS", style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground))
                        OutlinedTextField(
                            value = state.email,
                            onValueChange = viewModel::onEmailChange,
                            placeholder = { Text("you@example.com") },
                            leadingIcon = { Icon(DawaIcons.Mail, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                            shape = DawaShapes.inputField,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("PASSWORD", style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground))
                            if (state.isLogin) {
                                Text(
                                    text = "Forgot password?",
                                    style = typo.caption.copy(color = palette.primary),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { viewModel.setStage(AuthStage.FORGOT_PASSWORD) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                        }
                        OutlinedTextField(
                            value = state.password,
                            onValueChange = viewModel::onPasswordChange,
                            placeholder = { Text("••••••••") },
                            leadingIcon = { Icon(DawaIcons.Lock, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                IconButton(onClick = viewModel::toggleShowPassword) {
                                    Icon(
                                        if (state.showPassword) DawaIcons.EyeOff else DawaIcons.Eye,
                                        contentDescription = "Toggle password visibility",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                            visualTransformation = if (state.showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                            shape = DawaShapes.inputField,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (!state.isLogin) {
                            PasswordStrengthMeter(password = state.password)
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Switch(checked = prefs.rememberMe, onCheckedChange = viewModel::setRememberMe)
                        Text(
                            text = "Keep me signed in on this device",
                            style = typo.caption.copy(fontSize = 13.sp, color = palette.mutedForeground),
                        )
                    }

                    EditorialPillButton(
                        text = when {
                            state.loading -> "Authenticating..."
                            state.isLogin -> "Sign In"
                            else -> "Create Account"
                        },
                        enabled = !state.loading,
                        onClick = { viewModel.submitForm(onAuthenticated) },
                        modifier = Modifier.fillMaxWidth(),
                        trailingChip = {
                            if (state.loading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.primary)
                            } else {
                                Icon(DawaIcons.ArrowRight, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                            }
                        },
                    )

                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = palette.border)
                        Text(
                            text = "OR CONTINUE WITH",
                            style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground),
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = palette.border)
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clickable(enabled = !state.loading) {
                                viewModel.signInWithGoogle(context, onAuthenticated)
                            },
                        shape = DawaShapes.pill,
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.border),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Text("G", style = typo.body.copy(color = Color(0xFF4285F4), fontSize = 17.sp))
                            Spacer(Modifier.width(10.dp))
                            Text("Sign in with Google", style = typo.body.copy(fontSize = 14.sp, color = palette.foreground))
                        }
                    }

                    TextButton(
                        onClick = { viewModel.continueLocalOnly(onContinueLocal) },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Icon(DawaIcons.ShieldDone, contentDescription = null, modifier = Modifier.size(14.dp), tint = palette.mutedForeground)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Use Encrypted Local-Only Mode (Offline)",
                            style = typo.caption.copy(color = palette.mutedForeground),
                        )
                    }
                }

                AuthStage.FORGOT_PASSWORD -> {
                    EditorialCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            EditorialIconActionButton(
                                icon = DawaIcons.ArrowLeft,
                                contentDescription = "Back to Sign In",
                                onClick = { viewModel.setStage(AuthStage.FORM) },
                                size = 42.dp,
                                iconSize = 18.dp,
                            )
                            Text(
                                text = buildAnnotatedString {
                                    append("Reset ")
                                    withStyle(SpanStyle(fontFamily = typo.serifAccent.fontFamily, fontStyle = typo.serifAccent.fontStyle, color = palette.mutedForeground)) {
                                        append("password.")
                                    }
                                },
                                style = typo.displayMedium.copy(fontSize = 28.sp, color = palette.foreground),
                            )
                            Text(
                                text = "Enter your registered email and we will send a secure link to restore access.",
                                style = typo.body.copy(fontSize = 14.sp, color = palette.mutedForeground),
                            )
                            OutlinedTextField(
                                value = state.email,
                                onValueChange = viewModel::onEmailChange,
                                placeholder = { Text("you@example.com") },
                                leadingIcon = { Icon(DawaIcons.Mail, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                singleLine = true,
                                shape = DawaShapes.inputField,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            EditorialPillButton(
                                text = if (state.loading) "Sending Link..." else "Send Reset Link",
                                enabled = !state.loading,
                                onClick = viewModel::sendPasswordReset,
                                modifier = Modifier.fillMaxWidth(),
                                trailingChip = {
                                    Icon(DawaIcons.ArrowRight, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                                },
                            )
                        }
                    }
                }

                AuthStage.AWAITING_VERIFICATION -> {
                    EditorialCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(palette.secondary)
                                    .border(1.dp, palette.border, RoundedCornerShape(18.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(DawaIcons.Mail, contentDescription = null, tint = palette.primary, modifier = Modifier.size(26.dp))
                            }
                            EditorialEyebrow(index = "02", label = "Email Verification", dotColor = palette.primary)
                            Text(
                                text = buildAnnotatedString {
                                    append("Verify your ")
                                    withStyle(SpanStyle(fontFamily = typo.serifAccent.fontFamily, fontStyle = typo.serifAccent.fontStyle, color = palette.mutedForeground)) {
                                        append("identity.")
                                    }
                                },
                                style = typo.displayMedium.copy(fontSize = 28.sp, color = palette.foreground),
                            )
                            Text(
                                text = "We sent a verification link to ${state.email}. Confirm your inbox to activate your clinical suite.",
                                style = typo.body.copy(fontSize = 14.sp, color = palette.mutedForeground),
                                textAlign = TextAlign.Center,
                            )
                            EditorialPillButton(
                                text = "I've Verified My Email",
                                enabled = !state.loading,
                                onClick = { viewModel.checkEmailVerified(onAuthenticated) },
                                modifier = Modifier.fillMaxWidth(),
                                trailingChip = {
                                    Icon(DawaIcons.CheckCircle, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                                },
                            )
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .clickable(enabled = !state.resending) { viewModel.resendVerification() },
                                shape = DawaShapes.pill,
                                color = palette.card,
                                border = BorderStroke(1.dp, palette.border),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                    Icon(DawaIcons.RefreshCw, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (state.resending) "Resending..." else "Resend Verification Email", style = typo.caption.copy(fontSize = 13.sp))
                                }
                            }
                            TextButton(onClick = { viewModel.setStage(AuthStage.FORM) }) {
                                Text("BACK TO FORM", style = typo.monoEyebrow.copy(color = palette.primary))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordStrengthMeter(password: String) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    var score = 0
    if (password.length >= 8) score++
    if (password.any { it.isUpperCase() }) score++
    if (password.any { it.isDigit() }) score++
    if (password.any { !it.isLetterOrDigit() }) score++

    val labels = listOf("Empty", "Weak", "Fair", "Strong", "Very Strong")
    val barColor = when (score) {
        1 -> palette.destructive
        2 -> palette.warning
        3 -> palette.primary
        4 -> palette.success
        else -> palette.border
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("PASSWORD STRENGTH", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground))
            Text(labels[score].uppercase(), style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = barColor))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            (1..4).forEach { seg ->
                val fill = animateColorAsState(if (score >= seg) barColor else palette.secondary, label = "pwSeg")
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(fill.value)
                )
            }
        }
    }
}
