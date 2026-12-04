package com.example.ui.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AvailabilityEngine
import com.example.domain.ShareFormatOption
import com.example.domain.TimeZoneCatalog
import com.example.model.ScheduleBlock
import com.example.model.TutorSettings
import com.example.ui.components.MandanaStampStrip
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.MonoFontFamily
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class ShareDateMode(val label: String) {
    SELECTED_DAY("Selected Day"),
    ENTIRE_WEEK("Entire Week"),
    MULTIPLE_DATES("Multiple Dates"),
    CUSTOM_RANGE("Custom Range")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShareAvailabilityScreen(
    selectedDateIst: LocalDate,
    settings: TutorSettings,
    blocks: List<ScheduleBlock>,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onCopiedMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val palette = LocalTutorPalette.current
    val context = LocalContext.current
    val configuredZones = remember(settings) { settings.activeDashboardZoneIds() }

    var dateMode by remember { mutableStateOf(ShareDateMode.SELECTED_DAY) }
    var anchorDate by remember(selectedDateIst) { mutableStateOf(selectedDateIst) }
    var multiSelectedDates by remember(selectedDateIst) { mutableStateOf(setOf(selectedDateIst)) }
    var rangeStartDate by remember(selectedDateIst) { mutableStateOf(selectedDateIst) }
    var rangeEndDate by remember(selectedDateIst) { mutableStateOf(selectedDateIst.plusDays(4)) }
    var customOutputZones by remember(configuredZones) { mutableStateOf(configuredZones) }

    val targetDates = remember(dateMode, anchorDate, multiSelectedDates, rangeStartDate, rangeEndDate) {
        when (dateMode) {
            ShareDateMode.SELECTED_DAY -> listOf(anchorDate)
            ShareDateMode.ENTIRE_WEEK -> {
                val start = anchorDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                (0L..6L).map { start.plusDays(it) }
            }
            ShareDateMode.MULTIPLE_DATES -> multiSelectedDates.sorted()
            ShareDateMode.CUSTOM_RANGE -> {
                val safeEnd = if (rangeEndDate.isBefore(rangeStartDate)) rangeStartDate else rangeEndDate
                val cappedEnd = if (safeEnd.toEpochDay() - rangeStartDate.toEpochDay() > 20) {
                    rangeStartDate.plusDays(20)
                } else {
                    safeEnd
                }
                val list = mutableListOf<LocalDate>()
                var cursor = rangeStartDate
                while (!cursor.isAfter(cappedEnd)) {
                    list.add(cursor)
                    cursor = cursor.plusDays(1)
                }
                list
            }
        }
    }

    val shareFormats = remember(targetDates, settings, blocks, customOutputZones) {
        AvailabilityEngine.buildShareFormats(
            dates = targetDates,
            settings = settings,
            blocks = blocks,
            customSelectedZoneIds = customOutputZones
        )
    }

    Scaffold(
        containerColor = palette.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(modifier = Modifier.background(palette.surface)) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = palette.surface,
                        titleContentColor = palette.ink
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("share_back_button")) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = palette.ink
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.label_share_availability),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${targetDates.size} day${if (targetDates.size == 1) "" else "s"} · Live free intervals",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkMuted
                            )
                        }
                    }
                )
                MandanaStampStrip(height = 12.dp)
                HorizontalDivider(color = palette.border)
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Date Scope Selector
                item(key = "scope_card") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.surface),
                        border = BorderStroke(1.dp, palette.border)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "1. Choose Date Scope",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.ink
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ShareDateMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = dateMode == mode,
                                        onClick = { dateMode = mode },
                                        label = { Text(mode.label) },
                                        modifier = Modifier.testTag("share_mode_${mode.name.lowercase()}"),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = palette.accentSoft,
                                            selectedLabelColor = palette.accentDark
                                        )
                                    )
                                }
                            }

                            when (dateMode) {
                                ShareDateMode.SELECTED_DAY -> {
                                    CompactDateControl(
                                        label = "Selected Day (IST)",
                                        displayValue = TimeZoneCatalog.formatDateHeading(anchorDate),
                                        onPrev = { anchorDate = anchorDate.minusDays(1) },
                                        onNext = { anchorDate = anchorDate.plusDays(1) }
                                    )
                                }

                                ShareDateMode.ENTIRE_WEEK -> {
                                    val start = anchorDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                                    val end = start.plusDays(6)
                                    CompactDateControl(
                                        label = "Week Window (Mon – Sun IST)",
                                        displayValue = "${TimeZoneCatalog.formatShortDate(start)} – ${TimeZoneCatalog.formatShortDate(end)}",
                                        onPrev = { anchorDate = anchorDate.minusWeeks(1) },
                                        onNext = { anchorDate = anchorDate.plusWeeks(1) }
                                    )
                                }

                                ShareDateMode.MULTIPLE_DATES -> {
                                    MultiDateGridSelector(
                                        baseDate = selectedDateIst,
                                        selectedDates = multiSelectedDates,
                                        onToggleDate = { date ->
                                            multiSelectedDates = if (date in multiSelectedDates) {
                                                if (multiSelectedDates.size > 1) multiSelectedDates - date
                                                else multiSelectedDates
                                            } else {
                                                multiSelectedDates + date
                                            }
                                        }
                                    )
                                }

                                ShareDateMode.CUSTOM_RANGE -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        CompactDateControl(
                                            label = "Start Date (IST)",
                                            displayValue = TimeZoneCatalog.formatDateHeading(rangeStartDate),
                                            onPrev = { rangeStartDate = rangeStartDate.minusDays(1) },
                                            onNext = {
                                                val next = rangeStartDate.plusDays(1)
                                                rangeStartDate = next
                                                if (rangeEndDate.isBefore(next)) rangeEndDate = next
                                            }
                                        )
                                        CompactDateControl(
                                            label = "End Date (IST · max 21 days)",
                                            displayValue = TimeZoneCatalog.formatDateHeading(rangeEndDate),
                                            onPrev = {
                                                val prev = rangeEndDate.minusDays(1)
                                                if (!prev.isBefore(rangeStartDate)) rangeEndDate = prev
                                            },
                                            onNext = {
                                                val next = rangeEndDate.plusDays(1)
                                                if (next.toEpochDay() - rangeStartDate.toEpochDay() <= 20) {
                                                    rangeEndDate = next
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Output Time Zones Selector (from Settings)
                item(key = "output_zones_card") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.surface),
                        border = BorderStroke(1.dp, palette.border)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "2. Output Time Zones",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.ink
                            )
                            Text(
                                text = "Toggle any combination of your configured Settings time zones for the top custom card, or copy any ready-made format below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkMuted
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                configuredZones.forEach { tzId ->
                                    val opt = TimeZoneCatalog.optionFor(tzId)
                                    val selected = tzId in customOutputZones
                                    val dateAbbrev = targetDates.firstOrNull()?.let {
                                        TimeZoneCatalog.seasonalAbbreviationForDate(tzId, it)
                                    } ?: opt.shortCode
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            customOutputZones = if (selected) {
                                                if (customOutputZones.size > 1) customOutputZones - tzId
                                                else customOutputZones
                                            } else {
                                                configuredZones.filter { it in customOutputZones || it == tzId }
                                            }
                                        },
                                        leadingIcon = if (selected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else null,
                                        label = { Text("${opt.shortCode} ($dateAbbrev)") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = palette.availableSoft,
                                            selectedLabelColor = palette.availableDark
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Dynamically Generated Copy Cards for Every Format
                item(key = "formats_header") {
                    Text(
                        text = "READY-TO-COPY FORMATS (${shareFormats.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.inkMuted,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                    )
                }

                items(shareFormats, key = { it.id }) { format ->
                    ShareFormatCard(
                        format = format,
                        onCopy = {
                            copyToClipboard(context, format.title, format.formattedText)
                            onCopiedMessage("Copied \"${format.title}\" availability")
                        },
                        onSystemShare = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                putExtra(Intent.EXTRA_TEXT, format.formattedText)
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share ${format.title}"))
                        }
                    )
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun CompactDateControl(
    label: String,
    displayValue: String,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    val palette = LocalTutorPalette.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.background,
        border = BorderStroke(1.dp, palette.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onPrev) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Previous",
                    tint = palette.ink
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.inkMuted
                )
                Text(
                    text = displayValue,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.ink
                )
            }
            IconButton(onClick = onNext) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Next",
                    tint = palette.ink
                )
            }
        }
    }
}

@Composable
private fun MultiDateGridSelector(
    baseDate: LocalDate,
    selectedDates: Set<LocalDate>,
    onToggleDate: (LocalDate) -> Unit
) {
    val palette = LocalTutorPalette.current
    val startMonday = remember(baseDate) {
        baseDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val gridDays = remember(startMonday) { (0L..20L).map { startMonday.plusDays(it) } }
    val weeks = remember(gridDays) { gridDays.chunked(7) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Tap dates to include (${selectedDates.size} selected)",
            style = MaterialTheme.typography.bodySmall,
            color = palette.inkSecondary
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                Text(
                    text = d,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.inkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        weeks.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row.forEach { day ->
                    val chosen = day in selectedDates
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (chosen) palette.accent else palette.background)
                            .clickable { onToggleDate(day) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = day.dayOfMonth.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (chosen) {
                                if (palette.isDark) Color(0xFF0B1120) else Color.White
                            } else {
                                palette.ink
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareFormatCard(
    format: ShareFormatOption,
    onCopy: () -> Unit,
    onSystemShare: () -> Unit
) {
    val palette = LocalTutorPalette.current
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(1.dp, palette.border)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = format.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.ink
                    )
                    Text(
                        text = format.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkMuted
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onSystemShare,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.cd_share_text),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Button(
                        onClick = onCopy,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.available,
                            contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White
                        ),
                        modifier = Modifier
                            .height(38.dp)
                            .testTag("copy_format_${format.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_text),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Copy",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = palette.border)
            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = palette.background,
                border = BorderStroke(1.dp, palette.availableBorder.copy(alpha = 0.7f))
            ) {
                Text(
                    text = format.formattedText,
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.ink,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}
