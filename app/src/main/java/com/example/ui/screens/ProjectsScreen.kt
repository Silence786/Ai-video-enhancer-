package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.repository.StudioProject
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSectionHeader
import com.example.ui.components.GlassTonalButton
import com.example.ui.theme.LocalUltraGlass
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ProjectSort(val label: String) {
    RECENT("Recent"),
    NAME("Name A–Z"),
    TYPE("Media Type")
}

@Composable
fun ProjectsScreen(
    projects: List<StudioProject>,
    autoSaveEnabled: Boolean,
    onCreateFromUri: (List<Uri>) -> Unit,
    onOpenProject: (String) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onShareFile: (File) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalUltraGlass.current
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(ProjectSort.RECENT) }
    var renameTarget by remember { mutableStateOf<StudioProject?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<StudioProject?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(5)
    ) { uris -> if (uris.isNotEmpty()) onCreateFromUri(uris) }

    val filtered = remember(projects, searchQuery, sortMode) {
        projects
            .filter {
                searchQuery.isBlank() ||
                    it.name.contains(searchQuery, ignoreCase = true) ||
                    it.asset.mediaType.name.contains(searchQuery, ignoreCase = true)
            }
            .let { list ->
                when (sortMode) {
                    ProjectSort.RECENT -> list.sortedByDescending { it.updatedAt }
                    ProjectSort.NAME -> list.sortedBy { it.name.lowercase() }
                    ProjectSort.TYPE -> list.sortedBy { it.asset.mediaType.name }
                }
            }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Project Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameProject(target.id, renameText)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Project?") },
            text = { Text("Delete '${target.name}' from local project storage? Original device media will not be deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteProject(target.id)
                    deleteTarget = null
                }) { Text("Delete", color = glass.danger) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }

    val dateFormatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassSectionHeader(
                title = "Projects & Exports",
                subtitle = if (autoSaveEnabled) "Local Room Storage • Auto-Save Active" else "Local Room Storage",
                trailing = {
                    GlassPrimaryButton(
                        text = "New",
                        icon = Icons.Rounded.Add,
                        onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        },
                        testTag = "projects_new_button"
                    )
                }
            )
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                label = { Text("Search projects...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                ProjectSort.entries.forEach { mode ->
                    FilterChip(
                        selected = sortMode == mode,
                        onClick = { sortMode = mode },
                        label = { Text(mode.label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                GlassCard {
                    Text("No projects match your filter.", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Tap '+ New' above to import media and create a new enhancement project.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { proj ->
                GlassCard(
                    onClick = { onOpenProject(proj.id) },
                    modifier = Modifier.testTag("project_card_${proj.id}")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!proj.thumbnailPath.isNullOrBlank() && File(proj.thumbnailPath).exists()) {
                                AsyncImage(
                                    model = File(proj.thumbnailPath),
                                    contentDescription = proj.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = glass.accentCyan)
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = proj.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${proj.asset.mediaType.name} • ${proj.asset.resolutionLabel} • ${proj.asset.formattedSize}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Updated ${dateFormatter.format(Date(proj.updatedAt))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.accentCyan
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = {
                                    renameTarget = proj
                                    renameText = proj.name
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Rename Project")
                            }
                            IconButton(
                                onClick = { onDuplicateProject(proj.id) },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate Project")
                            }
                            IconButton(
                                onClick = { deleteTarget = proj },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete Project", tint = glass.danger)
                            }
                        }
                        val exportFile = proj.lastExportPath?.let { File(it) }?.takeIf { it.exists() }
                        if (exportFile != null) {
                            GlassTonalButton(
                                text = "Share Export",
                                icon = Icons.Rounded.Share,
                                onClick = { onShareFile(exportFile) }
                            )
                        }
                    }
                }
            }
        }
    }
}
