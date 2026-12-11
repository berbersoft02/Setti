package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.HistoryFilter
import com.example.data.HydrationAnalytics
import com.example.data.UserSettings
import com.example.data.WaterLog
import com.example.data.WeeklyDayBar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val QUICK_ADD_PRESETS_ML = listOf(150, 250, 330, 500)

@Composable
fun HistoryScreen(
    userSettings: UserSettings,
    allLogs: List<WaterLog>,
    onDeleteLog: (Int) -> Unit,
    onAddCustomLog: (Int) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var customAmountText by remember { mutableStateOf("250") }
    var selectedFilter by remember { mutableStateOf(HistoryFilter.ALL) }

    val todayStr = HydrationAnalytics.formatDate(System.currentTimeMillis())
    val todayLogs = allLogs.filter { it.dateString == todayStr }
    val totalTodayMl = todayLogs.sumOf { it.amountMl }
    val targetMl = userSettings.totalGoalMl
    val isGoalAchieved = targetMl > 0 && totalTodayMl >= targetMl
    val stats = remember(allLogs, targetMl, todayStr) {
        HydrationAnalytics.computeStats(allLogs, targetMl, todayStr)
    }
    val weeklySeries = remember(allLogs, targetMl, todayStr) {
        HydrationAnalytics.computeRecentDaysSeries(allLogs, targetMl, days = 7, referenceDate = todayStr)
    }
    val filteredLogs = remember(allLogs, selectedFilter, todayStr) {
        HydrationAnalytics.filterLogs(allLogs, selectedFilter, referenceDate = todayStr)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .testTag("history_list"),
        contentPadding = PaddingValues(vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Daily Summary Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(4.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp))
                    .testTag("history_summary_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "Aujourd'hui",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            )
                        }

                        if (isGoalAchieved) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondary,
                                shape = RoundedCornerShape(50.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.EmojiEvents,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Objectif atteint !",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = MaterialTheme.colorScheme.onSecondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Total bu",
                                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                            )
                            Text(
                                text = "${totalTodayMl} ml / ${targetMl} ml",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            )
                        }

                        Button(
                            onClick = { showAddDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("btn_add_manual_log")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ajouter", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Streak & Statistics Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    .testTag("history_stats_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatColumn(
                        value = "🔥 ${stats.currentStreakDays} j",
                        label = "Série",
                        valueColor = MaterialTheme.colorScheme.primary,
                        valueTag = "streak_count"
                    )
                    StatDivider()
                    StatColumn(
                        value = "🏆 ${stats.bestStreakDays} j",
                        label = "Record",
                        valueColor = MaterialTheme.colorScheme.primary,
                        valueTag = "best_streak_count"
                    )
                    StatDivider()
                    StatColumn(
                        value = "${stats.averageDailyMl} ml",
                        label = "Moyenne / j",
                        valueColor = MaterialTheme.colorScheme.primary
                    )
                    StatDivider()
                    StatColumn(
                        value = "${stats.completionRatePercent}%",
                        label = "Réussi",
                        valueColor = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }

        // 7-Day Weekly Hydration Chart Card
        item {
            WeeklyHydrationCard(weeklySeries = weeklySeries)
        }

        // Section Title & Filter Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Journal des verres bu",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Triple(HistoryFilter.TODAY, "Aujourd'hui", "filter_today"),
                        Triple(HistoryFilter.WEEK, "7 jours", "filter_week"),
                        Triple(HistoryFilter.ALL, "Tout", "filter_all")
                    ).forEach { (filter, label, tag) ->
                        val isSelected = selectedFilter == filter
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedFilter = filter },
                            label = {
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                )
                            },
                            modifier = Modifier.testTag(tag),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }
            }
        }

        // Water Logs List or Empty State
        if (filteredLogs.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp)
                        .testTag("empty_logs_state"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WaterDrop,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.outline
                        )
                        Text(
                            text = if (allLogs.isEmpty()) {
                                "Aucun verre d'eau enregistré pour le moment."
                            } else {
                                "Aucun verre enregistré pour cette période."
                            },
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
        } else {
            items(filteredLogs, key = { it.id }) { log ->
                val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
                val timeStr = timeFormat.format(Date(log.timestamp))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
                        .testTag("log_item_${log.id}"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(
                                        MaterialTheme.colorScheme.secondaryContainer,
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WaterDrop,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            Column {
                                Text(
                                    text = "+${log.amountMl} ml",
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                )
                                Text(
                                    text = "${log.dateString} à $timeStr",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }

                        IconButton(
                            onClick = { onDeleteLog(log.id) },
                            modifier = Modifier.testTag("delete_log_${log.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Supprimer l'entrée",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    // Add Manual Water Log Dialog
    if (showAddDialog) {
        val parsedAmount = customAmountText.toIntOrNull()
        val isAmountValid = parsedAmount != null && parsedAmount in 1..5000

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = {
                Text(
                    text = "Ajouter de l'eau manuellement",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Choisissez un format rapide ou entrez les millilitres :",
                        style = MaterialTheme.typography.bodyLarge
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QUICK_ADD_PRESETS_ML.forEach { preset ->
                            val isPresetSelected = parsedAmount == preset
                            FilterChip(
                                selected = isPresetSelected,
                                onClick = { customAmountText = preset.toString() },
                                label = {
                                    Text(
                                        text = "${preset}",
                                        maxLines = 1,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isPresetSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("preset_amount_$preset"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }

                    OutlinedTextField(
                        value = customAmountText,
                        onValueChange = { customAmountText = it.filter { char -> char.isDigit() } },
                        label = { Text("Quantité (ml)") },
                        isError = !isAmountValid,
                        supportingText = {
                            if (!isAmountValid) {
                                Text("Entrez une valeur entre 1 et 5000 ml")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_manual_amount"),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        parsedAmount?.let { amount ->
                            onAddCustomLog(amount)
                            showAddDialog = false
                        }
                    },
                    enabled = isAmountValid,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("btn_confirm_manual_log")
                ) {
                    Text("Valider")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Annuler")
                }
            }
        )
    }
}

@Composable
private fun StatColumn(
    value: String,
    label: String,
    valueColor: androidx.compose.ui.graphics.Color,
    valueTag: String? = null
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                color = valueColor
            ),
            modifier = if (valueTag != null) Modifier.testTag(valueTag) else Modifier
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
    }
}

@Composable
private fun StatDivider() {
    Box(
        modifier = Modifier
            .height(32.dp)
            .width(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@Composable
private fun WeeklyHydrationCard(weeklySeries: List<WeeklyDayBar>) {
    val daysGoalMet = weeklySeries.count { it.isGoalAchieved }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .testTag("weekly_chart_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tendance sur 7 jours",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                )
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier.testTag("weekly_goal_badge")
                ) {
                    Text(
                        text = "$daysGoalMet/7 objectifs",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                weeklySeries.forEach { day ->
                    val fillRatio = (day.percentage.coerceIn(0, 100) / 100f)
                        .let { if (day.totalMl > 0) it.coerceAtLeast(0.12f) else 0f }
                    val barColor = when {
                        day.isGoalAchieved -> MaterialTheme.colorScheme.secondary
                        day.totalMl > 0 -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    }
                    val volumeLabel = when {
                        day.totalMl >= 1000 -> String.format(Locale.getDefault(), "%.1fL", day.totalMl / 1000f)
                        day.totalMl > 0 -> "${day.totalMl}"
                        else -> "0"
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("day_bar_${day.dateString}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = volumeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (day.isGoalAchieved) FontWeight.Bold else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            maxLines = 1
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.65f)
                                .height(72.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            if (fillRatio > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(fillRatio)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(barColor)
                                )
                            }
                        }

                        Text(
                            text = day.dayLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (day.isToday) FontWeight.Black else FontWeight.Medium,
                                color = if (day.isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
