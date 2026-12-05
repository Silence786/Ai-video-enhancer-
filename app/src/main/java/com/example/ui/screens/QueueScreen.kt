package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.JobStatus
import com.example.data.local.ProcessingJobEntity
import com.example.engine.ExportNotificationHelper
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSectionHeader
import com.example.ui.components.GlassTonalButton
import com.example.ui.theme.LocalUltraGlass
import java.io.File

@Composable
fun QueueScreen(
    jobs: List<ProcessingJobEntity>,
    onPauseJob: (String) -> Unit,
    onResumeJob: (String) -> Unit,
    onCancelJob: (String) -> Unit,
    onBoostPriority: (String) -> Unit,
    onClearHistory: () -> Unit,
    onShareFile: (File) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalUltraGlass.current
    val context = LocalContext.current
    var hasNotifPerm by remember { mutableStateOf(ExportNotificationHelper.hasPermission(context)) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassSectionHeader(
                title = "Background Task Manager",
                subtitle = "${jobs.count { it.status == JobStatus.RUNNING.name || it.status == JobStatus.QUEUED.name }} active • ${jobs.size} total",
                trailing = {
                    if (jobs.any { it.status == JobStatus.COMPLETED.name || it.status == JobStatus.FAILED.name || it.status == JobStatus.CANCELLED.name }) {
                        GlassTonalButton(
                            text = "Clear History",
                            icon = Icons.Rounded.DeleteSweep,
                            onClick = onClearHistory,
                            testTag = "queue_clear_history_button"
                        )
                    }
                }
            )
        }

        if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = glass.accentCyan)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable Export Completion Alerts", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Optional permission to alert you when long 4K video exports finish.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        GlassTonalButton(
                            text = "Allow",
                            onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        )
                    }
                }
            }
        }

        item {
            GlassCard {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = glass.accentViolet)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Android OS Background Policy: Active hardware video encoding runs smoothly while the app is open. If the OS suspends the app under battery saver, interrupted jobs are preserved and can be resumed here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (jobs.isEmpty()) {
            item {
                GlassCard {
                    Text("Processing Queue is Empty", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Export a photo, video, or audio project from the Studio to track real progress, processing speed, and job history here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(jobs, key = { it.id }) { job ->
                val statusColor = when (job.status) {
                    JobStatus.COMPLETED.name -> glass.success
                    JobStatus.FAILED.name, JobStatus.CANCELLED.name -> glass.danger
                    JobStatus.PAUSED.name -> glass.warning
                    else -> glass.accentCyan
                }

                GlassCard(modifier = Modifier.testTag("queue_job_${job.id}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(job.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${job.mediaType} • Priority ${job.priority} • ${job.speedLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = statusColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = job.status,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { job.progress.coerceIn(0f, 1f) },
                        color = statusColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )

                    if (!job.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(job.errorMessage, style = MaterialTheme.typography.bodySmall, color = glass.danger)
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (job.status) {
                            JobStatus.QUEUED.name -> {
                                GlassTonalButton("Prioritize", onClick = { onBoostPriority(job.id) }, icon = Icons.Rounded.ArrowUpward)
                                GlassTonalButton("Pause", onClick = { onPauseJob(job.id) }, icon = Icons.Rounded.Pause)
                                GlassTonalButton("Cancel", onClick = { onCancelJob(job.id) }, icon = Icons.Rounded.Cancel, accentColor = glass.danger)
                            }
                            JobStatus.RUNNING.name -> {
                                GlassTonalButton("Pause", onClick = { onPauseJob(job.id) }, icon = Icons.Rounded.Pause)
                                GlassTonalButton("Cancel", onClick = { onCancelJob(job.id) }, icon = Icons.Rounded.Cancel, accentColor = glass.danger)
                            }
                            JobStatus.PAUSED.name -> {
                                GlassTonalButton("Resume", onClick = { onResumeJob(job.id) }, icon = Icons.Rounded.PlayArrow)
                                GlassTonalButton("Cancel", onClick = { onCancelJob(job.id) }, icon = Icons.Rounded.Cancel, accentColor = glass.danger)
                            }
                            JobStatus.FAILED.name -> {
                                GlassTonalButton("Retry", onClick = { onResumeJob(job.id) }, icon = Icons.Rounded.Refresh)
                            }
                            JobStatus.COMPLETED.name -> {
                                val outFile = job.outputPath?.let { File(it) }?.takeIf { it.exists() }
                                if (outFile != null) {
                                    GlassTonalButton(
                                        text = "Share (${job.outputSizeBytes / 1024} KB)",
                                        icon = Icons.Rounded.Share,
                                        onClick = { onShareFile(outFile) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
