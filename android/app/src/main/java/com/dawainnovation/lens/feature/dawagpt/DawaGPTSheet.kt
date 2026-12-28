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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.core.data.model.ChatMessage
import com.dawainnovation.lens.core.util.HapticImpactStyle
import com.dawainnovation.lens.ui.components.DawaAssetImage
import com.dawainnovation.lens.ui.components.DawaMarkdownText
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.components.DawaDialogTone
import com.dawainnovation.lens.ui.components.DawaEditorialDialog
import com.dawainnovation.lens.ui.components.SuppressWindowScrollbars
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SAMPLE_PROMPTS = listOf(
    "Does Panadol interact with Ibuprofen?",
    "What food or drinks go well with my medicine?",
    "What chewables or soft foods can a child take with this?",
    "How many days of meds do I have left?",
    "Add a medicine reminder for 8:00 AM…",
    "Is it safe to take my pills with milk?",
    "Log my morning dose of Metformin…",
    "Open my Med Vault",
    "Refill my Metformin stock to 30",
    "Contact support for Uganda",
    "What are the side effects of Amoxicillin?",
)

/**
 * Floating DawaGPT Trigger Button matching `src/components/DawaGPT.tsx` lines 742-764:
 * 56dp rounded-full card surface with crisp bundled `images/dawa-gpt.webp` icon.
 */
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
            .padding(end = 16.dp, bottom = 76.dp),
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = palette.card,
            border = BorderStroke(1.dp, palette.border),
            shadowElevation = 8.dp,
            modifier = Modifier.size(56.dp),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                DawaAssetImage(
                    assetPath = "images/dawa-gpt.webp",
                    contentDescription = "Open DawaGPT",
                    contentScale = ContentScale.Fit,
                    placeholderColor = null,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
    }
}

/**
 * 1:1 Compose implementation of `src/components/DawaGPT.tsx` bottom sheet:
 * - `#F5F5F7` light / `#161617` dark canvas
 * - Clean header with `36dp` rounded-[10px] `dawa-gpt.webp` badge, bold `DawaGPT` title,
 *   optional `Offline` amber pill, and circular `32dp` close button
 * - Assistant prose rendered directly in standard GFM Markdown (`DawaMarkdownText`) alongside
 *   `32dp` `dawa-gpt.webp` avatar; user messages in `bg-primary rounded-[18px] rounded-br-[4px]`
 * - Horizontal contextual suggestion chips + `rounded-[24px]` card composer with `40dp` circular Send
 */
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
    var showClearConfirm by remember { mutableStateOf(false) }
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
        viewModel.resolveActiveSuggestions(messages, currentRoute)
    }

    val sheetCanvasColor = if (palette.isDark) Color(0xFF161617) else Color(0xFFF5F5F7)
    val avatarBoxBg = if (palette.isDark) Color(0xFF272729) else Color(0xFFF5F5F7)

    ModalBottomSheet(
        onDismissRequest = { viewModel.close() },
        sheetState = sheetState,
        containerColor = sheetCanvasColor,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = null,
    ) {
        SuppressWindowScrollbars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .imePadding(),
        ) {
            // Top Drag Handle + Header matching DawaGPT.tsx lines 809-836
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.background.copy(alpha = 0.85f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(DawaShapes.pill)
                            .background(palette.mutedForeground.copy(alpha = 0.30f)),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(avatarBoxBg)
                                .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            DawaAssetImage(
                                assetPath = "images/dawa-gpt.webp",
                                contentDescription = "DawaGPT",
                                contentScale = ContentScale.Fit,
                                placeholderColor = null,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "DawaGPT",
                                style = DawaTheme.typography.titleMedium.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = palette.foreground,
                            )
                            if (!isOnline) {
                                Box(
                                    modifier = Modifier
                                        .clip(DawaShapes.pill)
                                        .background(Color(0xFFF59E0B).copy(alpha = 0.15f))
                                        .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.32f), DawaShapes.pill)
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = "Offline",
                                        style = DawaTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = Color(0xFFD97706),
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (messages.size > 1) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, palette.border, CircleShape)
                                    .clickable { showClearConfirm = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = DawaIcons.Delete,
                                    contentDescription = "Clear conversation",
                                    tint = palette.mutedForeground,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .border(1.dp, palette.border, CircleShape)
                                .clickable { viewModel.close() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = DawaIcons.ClosePlain,
                                contentDescription = "Close DawaGPT",
                                tint = palette.mutedForeground,
                                modifier = Modifier.size(17.dp),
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
                                Icon(DawaIcons.Danger, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "URGENT MEDICAL TRIAGE",
                                    style = DawaTheme.typography.labelLarge,
                                    color = palette.destructive,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable { viewModel.dismissEmergencyBanner() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = DawaIcons.ClosePlain,
                                    contentDescription = "Dismiss",
                                    tint = palette.mutedForeground,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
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
                        Icon(DawaIcons.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(16.dp))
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
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    items(
                        items = messages,
                        key = { it.id },
                        contentType = { it.role },
                    ) { msg ->
                        ChatMessageRow(
                            message = msg,
                            avatarBoxBg = avatarBoxBg,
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
                        item(key = "typing_indicator", contentType = "typing") {
                            TypingIndicatorRow(avatarBoxBg = avatarBoxBg)
                        }
                    }
                }

                // Floating "Latest message" pill matching DawaGPT.tsx lines 956-970
                if (isScrolledUp) {
                    Surface(
                        onClick = {
                            scope.launch {
                                if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
                            }
                        },
                        shape = DawaShapes.pill,
                        color = palette.card.copy(alpha = 0.95f),
                        border = BorderStroke(1.dp, palette.border),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(DawaIcons.ChevronDown, contentDescription = null, tint = palette.primary, modifier = Modifier.size(15.dp))
                            Text(
                                text = "Latest message",
                                style = DawaTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.foreground,
                            )
                        }
                    }
                }
            }

            // Footer: Contextual Suggestions + Composer matching DawaGPT.tsx lines 974-1031
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!isTyping && activeSuggestions.isNotEmpty() &&
                    (messages.isEmpty() || messages.lastOrNull()?.role == "assistant")
                ) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(activeSuggestions, key = { it }) { suggestion ->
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
                                    style = DawaTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                    color = palette.foreground,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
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
                                    text = when {
                                        !isOnline -> "Ask an offline cabinet or reminder command…"
                                        messages.size > 1 -> "Ask a follow-up or command…"
                                        else -> SAMPLE_PROMPTS[promptIdx]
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

                        if (isTyping) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(palette.destructive)
                                    .clickable {
                                        viewModel.haptics.impact(HapticImpactStyle.LIGHT, view)
                                        viewModel.stopStreaming()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color.White),
                                )
                            }
                        } else {
                            val canSend = inputValue.isNotBlank()
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (canSend) palette.primary else palette.primary.copy(alpha = 0.38f))
                                    .clickable(enabled = canSend) {
                                        val toSend = inputValue
                                        inputValue = ""
                                        viewModel.haptics.impact(HapticImpactStyle.MEDIUM, view)
                                        viewModel.sendMessage(toSend, currentRoute)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = DawaIcons.Send,
                                    contentDescription = "Send",
                                    tint = palette.primaryForeground,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                Text(
                    text = if (!isOnline) {
                        "Offline mode active. Dose logging, reminders, and cabinet actions work offline."
                    } else {
                        "DawaGPT can make mistakes. Please verify important medical information."
                    },
                    style = DawaTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = palette.mutedForeground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
            }
        }
    }

    if (showClearConfirm) {
        DawaEditorialDialog(
            onDismissRequest = { showClearConfirm = false },
            tone = DawaDialogTone.WARNING,
            eyebrow = "DAWAGPT",
            eyebrowIndex = "01",
            icon = DawaIcons.Trash2,
            title = "Clear Conversation?",
            message = "This removes all messages in your current DawaGPT chat thread.",
            confirmLabel = "Clear Chat",
            onConfirm = {
                showClearConfirm = false
                viewModel.clearConversation()
            },
            dismissLabel = "Cancel",
        )
    }
}

@Composable
private fun ChatMessageRow(
    message: ChatMessage,
    avatarBoxBg: Color,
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
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(
                    text = message.text,
                    style = DawaTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                    color = palette.primaryForeground,
                )
            }
        }
        return
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(avatarBoxBg)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            DawaAssetImage(
                assetPath = "images/dawa-gpt.webp",
                contentDescription = "AI",
                contentScale = ContentScale.Fit,
                placeholderColor = null,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (message.text.isNotBlank()) {
                DawaMarkdownText(
                    markdown = message.text,
                    color = palette.foreground,
                    fontSize = 14.5.sp,
                    lineHeight = 21.5.sp,
                    onNavigateRoute = onNavigateRoute,
                )
            }

            if (isRetryable) {
                OutlinedButton(
                    onClick = onRetry,
                    shape = DawaShapes.pill,
                    border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.5f)),
                ) {
                    Icon(DawaIcons.RefreshCw, contentDescription = null, tint = palette.warning, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Retry action", style = DawaTheme.typography.labelMedium, color = palette.warning)
                }
            }

            if (pendingConfirm != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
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
                            Icon(DawaIcons.Danger, contentDescription = null, tint = palette.destructive, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Confirm Action: ${pendingConfirm.action.confirmMessage ?: "Modify or delete clinical record"}",
                                style = DawaTheme.typography.labelMedium,
                                color = palette.destructive,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onApproveConfirm,
                                colors = ButtonDefaults.buttonColors(containerColor = palette.destructive),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.height(42.dp),
                            ) {
                                Text("Approve & Execute", style = DawaTheme.typography.labelSmall, color = Color.White)
                            }
                            OutlinedButton(
                                onClick = onCancelConfirm,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.height(42.dp),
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
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(DawaIcons.Phone, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
            Text(label, style = DawaTheme.typography.labelSmall, color = Color.White)
        }
    }
}

@Composable
private fun TypingIndicatorRow(avatarBoxBg: Color) {
    val palette = DawaTheme.palette
    val infinite = rememberInfiniteTransition(label = "typing")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(avatarBoxBg)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            DawaAssetImage(
                assetPath = "images/dawa-gpt.webp",
                contentDescription = "AI",
                contentScale = ContentScale.Fit,
                placeholderColor = null,
                modifier = Modifier.size(24.dp),
            )
        }
        Row(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(0, 150, 300).forEach { delayMs ->
                val alpha by infinite.animateFloat(
                    initialValue = 0.30f,
                    targetValue = 1.0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 600, delayMillis = delayMs),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "dotAlpha$delayMs",
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .graphicsLayer { this.alpha = alpha }
                        .clip(CircleShape)
                        .background(palette.primary),
                )
            }
        }
    }
}
