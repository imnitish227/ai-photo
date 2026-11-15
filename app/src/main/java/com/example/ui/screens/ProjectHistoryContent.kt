package com.example.ui.screens

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LensBlur
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.ProjectHistory
import com.example.ui.components.CheckerboardPattern
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.AccentPink
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.AccentTeal
import com.example.ui.theme.BorderColor
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.SemanticError
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.TextSecondary
import com.example.util.FileManager
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
fun ProjectHistoryContent(
    projects: List<ProjectHistory>,
    totalOfflineBytes: Long,
    onTogglePin: (ProjectHistory) -> Unit,
    onEditDetails: (Long, String, String) -> Unit,
    onReopenInStudio: (ProjectHistory) -> Unit,
    onDeleteProject: (ProjectHistory) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedToolFilter by remember { mutableStateOf("All") }
    var projectBeingEdited by remember { mutableStateOf<ProjectHistory?>(null) }

    val toolFilters = listOf("All", "Remover", "Enhancer", "Generator", "Transcribe", "Studio3D")

    val filteredProjects = remember(projects, searchQuery, selectedToolFilter) {
        projects.filter { project ->
            val matchesTool = selectedToolFilter == "All" ||
                project.toolType.equals(selectedToolFilter, ignoreCase = true)
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                project.title.contains(q, ignoreCase = true) ||
                project.promptOrNotes.contains(q, ignoreCase = true) ||
                project.engineName.contains(q, ignoreCase = true) ||
                project.parametersSummary.contains(q, ignoreCase = true)
            matchesTool && matchesQuery
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Offline Room storage summary banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(CardSurface)
                .border(1.dp, BorderColor, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.OfflinePin,
                    contentDescription = "Offline database active",
                    tint = SemanticSuccess,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Offline Room Vault • ${projects.size} Project(s)",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = formatBytesReadable(totalOfflineBytes),
                color = AccentCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Search input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = "Search project titles, prompts, or engines...",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = AccentCyan)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search", tint = Color.Gray)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedContainerColor = CardSurface,
                unfocusedContainerColor = CardSurface,
                focusedBorderColor = AccentCyan,
                unfocusedBorderColor = BorderColor
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("project_history_search_input")
        )

        // Filter row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(toolFilters) { filter ->
                val active = selectedToolFilter == filter
                val chipColor = toolColor(filter.lowercase())
                Surface(
                    onClick = { selectedToolFilter = filter },
                    shape = RoundedCornerShape(16.dp),
                    color = if (active) chipColor.copy(alpha = 0.18f) else DarkSurface,
                    border = BorderStroke(1.dp, if (active) chipColor else BorderColor),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("project_filter_$filter")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = when (filter) {
                                "Studio3D" -> "3D Renders"
                                else -> filter
                            },
                            color = if (active) chipColor else Color.LightGray,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (filteredProjects.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(CardSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = AccentPurple,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (projects.isEmpty()) "No Offline Projects Yet" else "No Matching Projects",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Processed cutouts, enhanced photos, AI images, 3D renders, and transcripts are stored locally in Room for offline access.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filteredProjects, key = { it.id }) { project ->
                    ProjectHistoryCard(
                        project = project,
                        onTogglePin = { onTogglePin(project) },
                        onEditDetails = { projectBeingEdited = project },
                        onReopenInStudio = { onReopenInStudio(project) },
                        onSaveToPictures = {
                            val outputPath = project.outputFilePath
                            val f = outputPath?.let(::File)
                            if (f != null && f.exists() && FileManager.saveToGallery(context, f)) {
                                Toast.makeText(context, "Saved to Pictures/AIPhotoStudio!", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "No downloadable image file on this record.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onDelete = { onDeleteProject(project) }
                    )
                }
            }
        }
    }

    // Rename & Notes Dialog
    if (projectBeingEdited != null) {
        val editing = projectBeingEdited!!
        var editedTitle by remember(editing.id) { mutableStateOf(editing.title) }
        var editedNotes by remember(editing.id) { mutableStateOf(editing.promptOrNotes) }

        AlertDialog(
            onDismissRequest = { projectBeingEdited = null },
            title = { Text("Edit Offline Project", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editedTitle,
                        onValueChange = { editedTitle = it },
                        label = { Text("Project Title") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = AccentCyan,
                            unfocusedBorderColor = BorderColor
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editedNotes,
                        onValueChange = { editedNotes = it },
                        label = { Text("Prompt / Notes") },
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = AccentCyan,
                            unfocusedBorderColor = BorderColor
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEditDetails(editing.id, editedTitle, editedNotes)
                        projectBeingEdited = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentCyan)
                ) {
                    Text("Save Changes", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { projectBeingEdited = null }) {
                    Text("Cancel", color = Color.LightGray)
                }
            },
            containerColor = CardSurface
        )
    }
}

@Composable
private fun ProjectHistoryCard(
    project: ProjectHistory,
    onTogglePin: () -> Unit,
    onEditDetails: () -> Unit,
    onReopenInStudio: () -> Unit,
    onSaveToPictures: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = toolColor(project.toolType)
    val thumbPath = project.outputFilePath ?: project.sourceFilePath
    val thumbBitmap = remember(thumbPath) {
        thumbPath?.let { path ->
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(
            width = if (project.isPinned) 1.5.dp else 1.dp,
            color = if (project.isPinned) accent else BorderColor
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("project_history_card_${project.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                // Thumbnail or Tool Badge
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(DarkSurface)
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (thumbBitmap != null) {
                        if (project.toolType == "remover") {
                            CheckerboardPattern(modifier = Modifier.fillMaxSize())
                        }
                        Image(
                            bitmap = thumbBitmap.asImageBitmap(),
                            contentDescription = project.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            imageVector = toolIcon(project.toolType),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = project.title,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onTogglePin,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (project.isPinned) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = if (project.isPinned) "Unpin project" else "Pin project",
                                tint = if (project.isPinned) accent else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Engine pill
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(accent.copy(alpha = 0.16f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = project.engineName,
                                color = accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (project.widthPx > 0 && project.heightPx > 0) {
                            Text(
                                text = "${project.widthPx}×${project.heightPx}",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            text = formatBytesReadable(project.fileSizeBytes),
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }

                    Text(
                        text = project.parametersSummary,
                        color = Color.LightGray,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (project.promptOrNotes.isNotBlank()) {
                        Text(
                            text = project.promptOrNotes,
                            color = TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                            .format(Date(project.updatedAt)),
                        color = TextSecondary.copy(alpha = 0.8f),
                        fontSize = 11.sp
                    )
                }
            }

            // Action strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onReopenInStudio,
                    shape = RoundedCornerShape(10.dp),
                    color = accent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .testTag("project_reopen_${project.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Open Studio", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                IconButton(
                    onClick = onEditDetails,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(DarkSurface)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit project details", tint = Color.White, modifier = Modifier.size(16.dp))
                }

                if (project.outputFilePath != null) {
                    IconButton(
                        onClick = onSaveToPictures,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(DarkSurface)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Save to Pictures", tint = AccentCyan, modifier = Modifier.size(16.dp))
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SemanticError.copy(alpha = 0.14f))
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete project", tint = SemanticError, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

private fun toolColor(toolType: String): Color = when (toolType) {
    "remover" -> AccentCyan
    "enhancer" -> AccentPurple
    "generator" -> AccentPink
    "transcribe" -> AccentTeal
    "studio3d" -> AccentIndigo
    else -> AccentCyan
}

private fun toolIcon(toolType: String) = when (toolType) {
    "remover" -> Icons.Default.FlipToBack
    "enhancer" -> Icons.Default.LensBlur
    "transcribe" -> Icons.Default.Mic
    "studio3d" -> Icons.Default.ViewInAr
    else -> Icons.Default.Palette
}

fun formatBytesReadable(bytes: Long): String {
    return when {
        bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024f * 1024f))
        bytes >= 1024L -> "${bytes / 1024L} KB"
        else -> "$bytes B"
    }
}
