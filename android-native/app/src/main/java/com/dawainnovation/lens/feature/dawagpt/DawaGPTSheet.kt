package com.dawainnovation.lens.feature.dawagpt

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dawainnovation.lens.core.data.model.ChatMessage
import com.dawainnovation.lens.core.util.HapticImpactStyle
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SAMPLE_PROMPTS = listOf(
    "Does Panadol interact with Ibuprofen?",
    "What food or drinks go well with my medicine?",
    "How many days of meds do I have left?",
    "Add a medicine reminder for 8:00 AM…",
    "Log my morning dose of Metformin…",
    "Open my Med Vault",
    "Refill my Metformin stock to 30",
    "Contact support for Uganda",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DawaGPTFloatingOrb(
    currentRoute: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val imeVisible = WindowInsets.isImeVisible
    val hiddenRoutes = setOf("scan", "welcome", "auth", "onboarding", "add_reminder")
    val visible = !imeVisible && currentRoute != null && hiddenRoutes.none { currentRoute.startsWith(it) }
    val palette = DawaTheme.palette

    AnimatedVisibility(
        visible = visible,
        enter = scaleIn() + fadeIn(),
        exit = scaleOut() + fadeOut(),
        modifier = modifier
            .navigationBarsPadding()
            .padding(end = 16.dp, bottom = 78.dp),
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = palette.card,
            border = BorderStroke(1.dp, palette.border),
            shadowElevation = 10.dp,
            modifier = Modifier.size(54.dp),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = "file:///android_asset/dawa-gpt.webp",
                    contentDescription = "Open DawaGPT",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DawaGPTSheet(
    currentRoute: String,
    viewModel: DawaGPTViewModel,
    onNavigate: (String) -> Unit,
) {
    val isOpen by viewModel.isOpen.collectAsState()
    if (!isOpen) return

    val palette = DawaTheme.palette
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val messages by viewModel.messages.collectAsState()
    val isTyping by viewModel.isTyping.collectAsState()
    val isOnline by viewModel.isOnline.collectAsState()
    val pendingConfirm by viewModel.pendingConfirmation.collectAsState()
    val retryableBotId by viewModel.retryableBotMessageId.collectAsState()
    val hasRedFlag by viewModel.hasRedFlagEmergency.collectAsState()
    val actionBanner by viewModel.actionStatusBanner.collectAsState()

    var inputValue by remember { mutableStateOf("") }
    var promptIdx by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(Unit) {
        viewModel.navigationEvents.collect { route ->
            onNavigate(route)
        }
    }

    LaunchedEffect(isOpen, inputValue, isTyping) {
        if (isOpen && inputValue.isEmpty() && !isTyping) {
            while (true) {
                delay(4_200L)
                promptIdx = (promptIdx + 1) % SAMPLE_PROMPTS.size
            }
        }
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val isScrolledUp by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            messages.size > 2 && lastVisible < messages.lastIndex
        }
    }

    val activeSuggestions = remember(messages, currentRoute) {
        val last = messages.lastOrNull()
        if (last?.role == "assistant" && last.suggestions.isNotEmpty()) {
            last.suggestions.take(3)
        } else {
            viewModel.contextualSuggestionsFor(currentRoute).take(3)
        }
    }

    ModalBottomSheet(
        onDismissRequest = { viewModel.close() },
        sheetState = sheetState,
        containerColor = if (palette.isDark) Color(0xFF161617) else Color(0xFFF5F5F7),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.90f)
                .imePadding(),
        ) {
            // Top Drag Handle + Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.background.copy(alpha = 0.90f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(DawaShapes.pill)
                            .background(palette.mutedForeground.copy(alpha = 0.32f)),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.card)
                                .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(
                                model = "file:///android_asset/dawa-gpt.webp",
                                contentDescription = "DawaGPT",
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "DawaGPT",
                                    style = DawaTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = palette.foreground,
                                )
                                if (!isOnline) {
                                    Box(
                                        modifier = Modifier
                                            .clip(DawaShapes.pill)
                                            .background(palette.warning.copy(alpha = 0.16f))
                                            .border(1.dp, palette.warning.copy(alpha = 0.35f), DawaShapes.pill)
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "Offline Guard",
                                            style = DawaTheme.typography.labelSmall,
                                            color = palette.warning,
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "EN · Luganda · Swahili Clinical Assistant",
                                style = DawaTheme.typography.monoSmall.copy(fontSize = 10.sp),
                                color = palette.mutedForeground,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = { viewModel.clearConversation() },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Reset Chat",
                                tint = palette.mutedForeground,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = { viewModel.close() },
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .border(1.dp, palette.border, CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close DawaGPT",
                                tint = palette.foreground,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                HorizontalDivider(color = palette.border)
            }

            // Emergency Red-Flag Triage Banner
            if (hasRedFlag) {
                Surface(
                    color = palette.destructive.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.40f)),
                    shape = DawaShapes.md,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "URGENT MEDICAL TRIAGE",
                                    style = DawaTheme.typography.labelLarge,
                                    color = palette.destructive,
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss",
                                tint = palette.mutedForeground,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { viewModel.dismissEmergencyBanner() },
                            )
                        }
                        Text(
                            text = "If you or someone nearby is experiencing a medical emergency, seek immediate hospital care or call Uganda emergency lines now:",
                            style = DawaTheme.typography.bodySmall,
                            color = palette.foreground,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            EmergencyDialChip("999 Ambulance") { viewModel.navigationManager.dialPhone("999") }
                            EmergencyDialChip("NDA 0800 101 999") { viewModel.navigationManager.dialPhone("0800101999") }
                            EmergencyDialChip("Support 0800 200 600") { viewModel.navigationManager.dialPhone("0800200600") }
                        }
                    }
                }
            }

            // Action Confirmation Feedback Toast Banner
            if (actionBanner != null) {
                Surface(
                    color = palette.success.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, palette.success.copy(alpha = 0.35f)),
                    shape = DawaShapes.md,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clickable { viewModel.dismissBanner() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(16.dp))
                        Text(
                            text = actionBanner.orEmpty(),
                            style = DawaTheme.typography.bodySmall,
                            color = palette.foreground,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Messages Scroll Area
            Box(modifier = Modifier.weight(1f)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(
                        items = messages,
                        key = { it.id },
                        contentType = { it.role },
                    ) { msg ->
                        ChatMessageBubble(
                            message = msg,
                            isRetryable = retryableBotId == msg.id && !isTyping,
                            pendingConfirm = pendingConfirm?.takeIf { it.botMessageId == msg.id && !isTyping },
                            onRetry = { viewModel.retryMissingAction() },
                            onApproveConfirm = { viewModel.approvePendingConfirmation() },
                            onCancelConfirm = { viewModel.cancelPendingConfirmation() },
                            onNavigateRoute = { route ->
                                viewModel.close()
                                onNavigate(route)
                            },
                        )
                    }

                    if (isTyping && messages.lastOrNull()?.text.isNullOrEmpty()) {
                        item {
                            TypingIndicatorRow()
                        }
                    }
                }

                // Floating "Latest message" pill
                if (isScrolledUp) {
                    Surface(
                        onClick = {
                            scope.launch {
                                if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
                            }
                        },
                        shape = DawaShapes.pill,
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.border),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                            Text("Latest message", style = DawaTheme.typography.labelSmall, color = palette.foreground)
                        }
                    }
                }
            }

            // Footer: Contextual Suggestions + Composer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!isTyping && activeSuggestions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        activeSuggestions.forEach { suggestion ->
                            Surface(
                                onClick = {
                                    viewModel.haptics.selection(view)
                                    viewModel.sendMessage(suggestion, currentRoute)
                                },
                                shape = DawaShapes.pill,
                                color = palette.card,
                                border = BorderStroke(1.dp, palette.border),
                            ) {
                                Text(
                                    text = suggestion,
                                    style = DawaTheme.typography.labelMedium,
                                    color = palette.foreground,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.border),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 8.dp),
                        ) {
                            if (inputValue.isEmpty()) {
                                Text(
                                    text = if (messages.size > 1) {
                                        "Ask a follow-up or command…"
                                    } else {
                                        SAMPLE_PROMPTS[promptIdx]
                                    },
                                    style = DawaTheme.typography.bodyMedium,
                                    color = palette.mutedForeground,
                                    maxLines = 1,
                                )
                            }
                            BasicTextField(
                                value = inputValue,
                                onValueChange = { inputValue = it },
                                textStyle = DawaTheme.typography.bodyMedium.copy(color = palette.foreground),
                                cursorBrush = SolidColor(palette.primary),
                                maxLines = 5,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        if (inputValue.isNotBlank() && !isTyping) {
                                            val toSend = inputValue
                                            inputValue = ""
                                            viewModel.haptics.impact(HapticImpactStyle.LIGHT, view)
                                            viewModel.sendMessage(toSend, currentRoute)
                                        }
                                    },
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        val canSend = inputValue.isNotBlank() && !isTyping
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (canSend) palette.primary else palette.primary.copy(alpha = 0.35f))
                                .clickable(enabled = canSend) {
                                    val toSend = inputValue
                                    inputValue = ""
                                    viewModel.haptics.impact(HapticImpactStyle.MEDIUM, view)
                                    viewModel.sendMessage(toSend, currentRoute)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send",
                                tint = palette.primaryForeground,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }

                Text(
                    text = if (!isOnline) {
                        "Offline mode active · Dose logging, reminders, and NDA stock checks run locally."
                    } else {
                        "DawaGPT can make mistakes. Verify important clinical guidance with your pharmacist or doctor."
                    },
                    style = DawaTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                    color = palette.mutedForeground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    isRetryable: Boolean,
    pendingConfirm: PendingConfirmation?,
    onRetry: () -> Unit,
    onApproveConfirm: () -> Unit,
    onCancelConfirm: () -> Unit,
    onNavigateRoute: (String) -> Unit,
) {
    val palette = DawaTheme.palette
    val isUser = message.role == "user"

    if (isUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp))
                    .background(palette.primary)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    text = message.text,
                    style = DawaTheme.typography.bodyMedium,
                    color = palette.primaryForeground,
                )
            }
        }
        return
    }

    val (annotated, routeLinks) = remember(message.text) {
        parseMarkdownAndLinks(message.text)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(palette.card)
                .border(1.dp, palette.border, RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = "file:///android_asset/dawa-gpt.webp",
                contentDescription = "AI",
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (message.text.isNotBlank()) {
                Text(
                    text = annotated,
                    style = DawaTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                    color = palette.foreground,
                )
            }

            if (routeLinks.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    routeLinks.forEach { (label, route) ->
                        Surface(
                            onClick = { onNavigateRoute(route) },
                            shape = DawaShapes.pill,
                            color = palette.primary.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.28f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = DawaTheme.typography.labelSmall,
                                    color = palette.primary,
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = palette.primary,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (!message.source.isNullOrBlank() && message.source != "System" && !message.isStreaming) {
                Text(
                    text = "SOURCE · ${message.source.uppercase()}",
                    style = DawaTheme.typography.eyebrow.copy(fontSize = 9.sp),
                    color = palette.mutedForeground,
                )
            }

            if (isRetryable) {
                OutlinedButton(
                    onClick = onRetry,
                    shape = DawaShapes.pill,
                    border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.5f)),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = palette.warning, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Retry action", style = DawaTheme.typography.labelMedium, color = palette.warning)
                }
            }

            if (pendingConfirm != null) {
                Surface(
                    shape = DawaShapes.md,
                    color = palette.destructive.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Confirm Action: ${pendingConfirm.action.confirmMessage ?: pendingConfirm.action.type}",
                                style = DawaTheme.typography.labelMedium,
                                color = palette.destructive,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onApproveConfirm,
                                colors = ButtonDefaults.buttonColors(containerColor = palette.destructive),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text("Approve & Execute", style = DawaTheme.typography.labelSmall, color = Color.White)
                            }
                            OutlinedButton(
                                onClick = onCancelConfirm,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text("Cancel", style = DawaTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmergencyDialChip(label: String, onClick: () -> Unit) {
    val palette = DawaTheme.palette
    Surface(
        onClick = onClick,
        shape = DawaShapes.pill,
        color = palette.destructive,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(Icons.Default.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
            Text(label, style = DawaTheme.typography.labelSmall, color = Color.White)
        }
    }
}

@Composable
private fun TypingIndicatorRow() {
    val palette = DawaTheme.palette
    val transition = rememberInfiniteTransition(label = "dawagpt_typing")

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(palette.card)
                .border(1.dp, palette.border, RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = "file:///android_asset/dawa-gpt.webp",
                contentDescription = "AI",
                modifier = Modifier.size(22.dp),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf(0, 150, 300).forEach { delayMs ->
                val alpha by transition.animateFloat(
                    initialValue = 0.25f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 600, delayMillis = delayMs),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "dot_$delayMs",
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .graphicsLayer { this.alpha = alpha }
                        .clip(CircleShape)
                        .background(palette.primary),
                )
            }
        }
    }
}

private fun parseMarkdownAndLinks(raw: String): Pair<AnnotatedString, List<Pair<String, String>>> {
    val links = mutableListOf<Pair<String, String>>()
    val linkRegex = Regex("\\[([^\\]]+)\\]\\(([^)]+)\\)")
    val textWithoutRawLinks = linkRegex.replace(raw) { m ->
        val label = m.groupValues[1]
        val href = m.groupValues[2]
        val resolved = DawaGPTViewModel.resolveInternalComposeRoute(href, label)
        if (resolved != null && links.none { it.second == resolved }) {
            links += label to resolved
        }
        label
    }

    val annotated = buildAnnotatedString {
        val boldItalicPattern = Regex("(\\*\\*[^*]+\\*\\*|\\*[^*\\n]+\\*)")
        var lastIndex = 0
        for (match in boldItalicPattern.findAll(textWithoutRawLinks)) {
            if (match.range.first > lastIndex) {
                append(textWithoutRawLinks.substring(lastIndex, match.range.first))
            }
            val token = match.value
            if (token.startsWith("**") && token.endsWith("**") && token.length > 4) {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(token.substring(2, token.length - 2))
                }
            } else if (token.startsWith("*") && token.endsWith("*") && token.length > 2) {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(token.substring(1, token.length - 1))
                }
            } else {
                append(token)
            }
            lastIndex = match.range.last + 1
        }
        if (lastIndex < textWithoutRawLinks.length) {
            append(textWithoutRawLinks.substring(lastIndex))
        }
    }

    return annotated to links
}
