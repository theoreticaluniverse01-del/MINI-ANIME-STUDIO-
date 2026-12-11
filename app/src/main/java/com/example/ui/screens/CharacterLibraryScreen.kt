package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.StudioCharacter
import com.example.data.model.StudioProject
import com.example.engine.ImageSheetProcessor
import com.example.ui.components.StudioBadge
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioSectionCard
import com.example.ui.components.hexToComposeColor
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MintEmerald
import com.example.ui.theme.RoseError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.StudioVoid
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.DataUiState

@Composable
fun CharacterLibraryScreen(
    project: StudioProject?,
    charactersState: DataUiState<List<StudioCharacter>>,
    activeCharacterId: String?,
    busy: Boolean,
    onSelectCharacter: (String) -> Unit,
    onUploadCharacterSheet: (Uri, String, String, String) -> Unit,
    onReplaceCharacterImage: (StudioCharacter, Uri) -> Unit,
    onUpdateCharacter: (StudioCharacter, String, String, String) -> Unit,
    onDeleteCharacter: (StudioCharacter) -> Unit,
    onGoToProjects: () -> Unit
) {
    if (project == null) {
        Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StudioEmptyState(
                    icon = Icons.Outlined.PeopleOutline,
                    title = "No Active Project",
                    subtitle = "Create or select a project first to manage its character library and reference sheets."
                )
                Button(
                    onClick = onGoToProjects,
                    colors = ButtonDefaults.buttonColors(containerColor = MintEmerald, contentColor = StudioVoid)
                ) { Text("Go to Studio Projects") }
            }
        }
        return
    }

    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var replaceTarget by remember { mutableStateOf<StudioCharacter?>(null) }
    var editTarget by remember { mutableStateOf<StudioCharacter?>(null) }
    var previewTarget by remember { mutableStateOf<StudioCharacter?>(null) }

    val newCharPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingUri = uri
        }
    }

    val replacePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = replaceTarget
        if (uri != null && target != null) {
            onReplaceCharacterImage(target, uri)
        }
        replaceTarget = null
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 840.dp)) {
                StudioSectionCard(
                    title = "Character Library & Reference Sheets",
                    trailing = {
                        Button(
                            onClick = {
                                newCharPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !busy,
                            colors = ButtonDefaults.buttonColors(containerColor = MintEmerald, contentColor = StudioVoid),
                            modifier = Modifier.testTag("upload_character_sheet_button")
                        ) {
                            Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Upload Sheet")
                        }
                    }
                ) {
                    Text(
                        text = "Upload PNG/JPG character model sheets using Android Photo Picker. Palette colors are extracted automatically and mapped to the stage rig.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    if (busy) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(color = MintEmerald, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Processing character reference sheet...", style = MaterialTheme.typography.bodySmall, color = MintEmerald)
                        }
                    }
                }
            }
        }

        when (charactersState) {
            is DataUiState.Loading -> {
                item {
                    Row(
                        modifier = Modifier.padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = MintEmerald, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(10.dp))
                        Text("Loading character library...", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }
            is DataUiState.Error -> {
                item {
                    Surface(
                        color = RoseError.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, RoseError.copy(alpha = 0.5f)),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()
                    ) {
                        Text(charactersState.message, color = RoseError, modifier = Modifier.padding(14.dp))
                    }
                }
            }
            is DataUiState.Success -> {
                val chars = charactersState.data
                if (chars.isEmpty()) {
                    item {
                        Box(modifier = Modifier.widthIn(max = 840.dp)) {
                            StudioEmptyState(
                                icon = Icons.Outlined.PeopleOutline,
                                title = "No Character Sheets Yet",
                                subtitle = "Tap \"Upload Sheet\" to add a character design sheet, preview it full-screen, and bind its color palette to the animation rig."
                            )
                        }
                    }
                } else {
                    items(chars, key = { it.id }) { character ->
                        val isActive = character.id == activeCharacterId
                        val bmp = remember(character.id, character.localImagePath, character.thumbnailBase64) {
                            ImageSheetProcessor.loadBitmap(character.localImagePath, character.thumbnailBase64)?.asImageBitmap()
                        }

                        Surface(
                            color = if (isActive) MintEmerald.copy(alpha = 0.08f) else StudioPanel,
                            border = BorderStroke(1.dp, if (isActive) MintEmerald else StudioOutline),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .widthIn(max = 840.dp)
                                .fillMaxWidth()
                                .clickable { onSelectCharacter(character.id) }
                                .testTag("character_card_${character.id}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    // Thumbnail Preview
                                    Surface(
                                        color = StudioPanelElevated,
                                        border = BorderStroke(1.dp, StudioOutline),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .size(104.dp)
                                            .clickable { previewTarget = character }
                                            .testTag("preview_character_image_${character.id}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (bmp != null) {
                                                Image(
                                                    bitmap = bmp,
                                                    contentDescription = "Reference sheet for ${character.name}",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(RoundedCornerShape(10.dp))
                                                )
                                                Surface(
                                                    color = StudioVoid.copy(alpha = 0.7f),
                                                    shape = CircleShape,
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .padding(6.dp)
                                                        .size(26.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(Icons.Outlined.ZoomIn, contentDescription = "Preview Full Sheet", tint = MintEmerald, modifier = Modifier.size(15.dp))
                                                    }
                                                }
                                            } else {
                                                Icon(Icons.Outlined.PeopleOutline, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(32.dp))
                                            }
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = character.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (character.role.isNotBlank()) {
                                                StudioBadge(character.role, ElectricCyan)
                                            }
                                            if (isActive) {
                                                StudioBadge("ACTIVE RIG", MintEmerald)
                                            }
                                        }

                                        if (character.notes.isNotBlank()) {
                                            Text(
                                                text = character.notes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                        }

                                        if (character.paletteHexes.isNotEmpty()) {
                                            Spacer(Modifier.height(4.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                character.paletteHexes.forEach { hex ->
                                                    Surface(
                                                        color = hexToComposeColor(hex),
                                                        shape = RoundedCornerShape(4.dp),
                                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                                        modifier = Modifier.size(20.dp)
                                                    ) {}
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { previewTarget = character },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Preview")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            replaceTarget = character
                                            replacePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Replace")
                                    }
                                    IconButton(onClick = { editTarget = character }) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "Edit Character", tint = TextSecondary)
                                    }
                                    IconButton(onClick = { onDeleteCharacter(character) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete Character", tint = RoseError)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingUri?.let { uri ->
        NewCharacterDialog(
            uri = uri,
            onDismiss = { pendingUri = null },
            onConfirm = { name, role, notes ->
                pendingUri = null
                onUploadCharacterSheet(uri, name, role, notes)
            }
        )
    }

    editTarget?.let { target ->
        EditCharacterDialog(
            character = target,
            onDismiss = { editTarget = null },
            onSave = { name, role, notes ->
                onUpdateCharacter(target, name, role, notes)
                editTarget = null
            }
        )
    }

    previewTarget?.let { target ->
        FullScreenSheetPreviewDialog(
            character = target,
            onDismiss = { previewTarget = null }
        )
    }
}

@Composable
private fun NewCharacterDialog(
    uri: Uri,
    onDismiss: () -> Unit,
    onConfirm: (name: String, role: String, notes: String) -> Unit
) {
    val context = LocalContext.current
    val previewBmp = remember(uri) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                android.graphics.BitmapFactory.decodeStream(stream)?.asImageBitmap()
            }
        }.getOrNull()
    }
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("Protagonist") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Character Reference Sheet") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (previewBmp != null) {
                    Image(
                        bitmap = previewBmp,
                        contentDescription = "Selected character sheet preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioVoid)
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Character Name") },
                    placeholder = { Text("e.g., Kaito Akira") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("character_name_input")
                )
                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it },
                    label = { Text("Role") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Design / Rig Notes") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, role, notes) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MintEmerald, contentColor = StudioVoid),
                modifier = Modifier.testTag("confirm_upload_character_button")
            ) { Text("Save Sheet") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun EditCharacterDialog(
    character: StudioCharacter,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var name by remember(character.id) { mutableStateOf(character.name) }
    var role by remember(character.id) { mutableStateOf(character.role) }
    var notes by remember(character.id) { mutableStateOf(character.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Character") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Role") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, role, notes) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MintEmerald, contentColor = StudioVoid)
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun FullScreenSheetPreviewDialog(
    character: StudioCharacter,
    onDismiss: () -> Unit
) {
    val bmp = remember(character.id, character.localImagePath, character.thumbnailBase64) {
        ImageSheetProcessor.loadBitmap(character.localImagePath, character.thumbnailBase64)?.asImageBitmap()
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = StudioVoid.copy(alpha = 0.96f),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioPanel)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(character.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text("Pinch to zoom • Drag to inspect details", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close Preview", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                offset += pan
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "Full character sheet preview for ${character.name}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                        )
                    } else {
                        Text("No image attached for ${character.name}", color = TextSecondary)
                    }
                }
            }
        }
    }
}
