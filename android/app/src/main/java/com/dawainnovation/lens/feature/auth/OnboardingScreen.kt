package com.dawainnovation.lens.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.ui.components.DawaAssetImage
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.SuppressWindowScrollbars
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialPillButton
import com.dawainnovation.lens.ui.components.EditorialSegmentRail
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    viewModel: AuthViewModel,
    onCompleted: () -> Unit,
) {
    val authState by viewModel.uiState.collectAsState()
    val profile by viewModel.userProfile.collectAsState()
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    var name by remember(profile) { mutableStateOf(profile?.name.orEmpty()) }
    var dateOfBirth by remember(profile) { mutableStateOf(profile?.dateOfBirth.orEmpty()) }
    var gender by remember(profile) { mutableStateOf(profile?.gender ?: "female") }
    var showDateModal by remember { mutableStateOf(false) }

    if (showDateModal) {
        val todayMs = System.currentTimeMillis()
        val pickerState = rememberDatePickerState(
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayMs
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDateModal = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            dateOfBirth = fmt.format(Date(millis))
                        }
                        showDateModal = false
                    }
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDateModal = false }) { Text("Cancel") }
            },
        ) {
            SuppressWindowScrollbars()
            DatePicker(state = pickerState)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.secondary)
                        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                        .padding(6.dp),
                ) {
                    DawaAssetImage(
                        assetPath = "images/logo.webp",
                        contentDescription = "Dawa Lens",
                        placeholderColor = null,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Text("Dawa Lens", style = typo.body.copy(fontSize = 15.sp, color = palette.foreground))
            }
            EditorialEyebrow(index = "02 / 02", label = "Profile Setup", dotColor = palette.primary)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).height(2.dp).clip(CircleShape).background(palette.foreground.copy(alpha = 0.3f)))
            Box(Modifier.weight(1f).height(2.dp).clip(CircleShape).background(palette.primary))
        }

        EditorialCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = buildAnnotatedString {
                            append("Personalize your ")
                            withStyle(SpanStyle(fontFamily = typo.serifAccent.fontFamily, fontStyle = typo.serifAccent.fontStyle, color = palette.mutedForeground)) {
                                append("clinical lens.")
                            }
                        },
                        style = typo.displayLarge.copy(fontSize = 32.sp, lineHeight = 35.sp, color = palette.foreground),
                    )
                    Text(
                        text = "A few essential details calibrate age-appropriate dosage checks and interaction alerts across your medicine cabinet.",
                        style = typo.body.copy(fontSize = 14.5.sp, color = palette.mutedForeground),
                    )
                }

                if (!authState.bannerMessage.isNullOrBlank()) {
                    Text(
                        text = authState.bannerMessage.orEmpty(),
                        style = typo.caption.copy(color = palette.destructive),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("FULL NAME", style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        placeholder = { Text("e.g. Sarah Nakato") },
                        leadingIcon = { Icon(DawaIcons.User, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = DawaShapes.inputField,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = palette.card,
                            unfocusedContainerColor = palette.secondary.copy(alpha = 0.55f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("DATE OF BIRTH", style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clickable { showDateModal = true },
                        shape = DawaShapes.inputField,
                        color = palette.secondary.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, palette.border),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(DawaIcons.Calendar, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = dateOfBirth.ifBlank { "Select your date of birth" },
                                style = typo.body.copy(
                                    fontSize = 14.5.sp,
                                    color = if (dateOfBirth.isBlank()) palette.mutedForeground else palette.foreground,
                                ),
                            )
                        }
                    }
                    Text(
                        text = "Calibrates pediatric, adult, and geriatric clinical safety checks.",
                        style = typo.caption.copy(color = palette.mutedForeground),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("BIOLOGICAL SEX", style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground))
                    EditorialSegmentRail(
                        options = listOf("Female", "Male"),
                        selectedIndex = if (gender == "male") 1 else 0,
                        onSelect = { gender = if (it == 1) "male" else "female" },
                    )
                }

                EditorialPillButton(
                    text = if (authState.loading) "Preparing Health Lens..." else "Continue to Dashboard",
                    enabled = !authState.loading,
                    onClick = { viewModel.submitOnboarding(name, dateOfBirth, gender, onCompleted) },
                    modifier = Modifier.fillMaxWidth(),
                    trailingChip = {
                        Icon(DawaIcons.ArrowRight, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                    },
                )
            }
        }

        Row(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(DawaIcons.ShieldDone, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Protected by AES-256 SQLCipher & Uganda DPA safeguards",
                style = typo.caption.copy(color = palette.mutedForeground, fontSize = 11.5.sp),
            )
        }
    }
}
