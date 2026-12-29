package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.PinnedStickerEntity
import com.example.data.StickerEntity
import com.example.ui.components.parseHexColor
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickersScreen(
    stickers: List<StickerEntity>,
    pinnedStickers: List<PinnedStickerEntity>,
    onImportPhotoSticker: (uri: Uri, name: String, emoji: String, shape: String, accentHex: String) -> Unit,
    onCreateEmojiSticker: (name: String, emoji: String, shape: String, accentHex: String) -> Unit,
    onDeleteSticker: (StickerEntity) -> Unit,
    onPinSticker: (StickerEntity) -> Unit,
    onJumpToPinned: (PinnedStickerEntity) -> Unit,
    onRemovePinned: (Long) -> Unit,
    onClearPinned: () -> Unit,
    onGoLive: () -> Unit,
) {
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }

    // Zero-permission Android Photo Picker (Play Policy compliant!)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pendingPhotoUri = uri
            showCreateSheet = true
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("INTERACTIVE 360° OVERLAYS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text("Photo Emoji Stickers", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Import your own photos as stickers, pin them anywhere inside the 360° space, and let viewers tap to react.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Creation CTAs
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    modifier = Modifier.weight(1.2f).testTag("pick_photo_sticker_button"),
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import Photo")
                }
                OutlinedButton(
                    onClick = {
                        pendingPhotoUri = null
                        showCreateSheet = true
                    },
                    modifier = Modifier.weight(1f).testTag("create_emoji_sticker_button"),
                ) {
                    Icon(Icons.Default.AddReaction, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Emoji")
                }
            }
        }

        // Pinned inside live 360° scene
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Pinned in 360° Space (${pinnedStickers.size})", style = MaterialTheme.typography.titleMedium)
                if (pinnedStickers.isNotEmpty()) {
                    TextButton(onClick = onClearPinned) {
                        Text("Clear All", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        if (pinnedStickers.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Tap Pin on any sticker below to drop it into your current 360° look direction.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(pinnedStickers, key = { it.id }) { pinned ->
                val accent = parseHexColor(pinned.accentHex, MaterialTheme.colorScheme.primary)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Text(pinned.emoji, fontSize = 24.sp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(pinned.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Yaw ${pinned.yawDeg.roundToInt()}° • Pitch ${pinned.pitchDeg.roundToInt()}° • ${pinned.reactionCount} reactions",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                onJumpToPinned(pinned)
                                onGoLive()
                            },
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = "Look at ${pinned.label}", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { onRemovePinned(pinned.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Unpin ${pinned.label}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Sticker library
        item {
            Text("Sticker Pack (${stickers.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
        }

        val rows = stickers.chunked(2)
        items(rows) { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { sticker ->
                    StickerLibraryCard(
                        sticker = sticker,
                        modifier = Modifier.weight(1f),
                        onPin = {
                            onPinSticker(sticker)
                            onGoLive()
                        },
                        onDelete = { onDeleteSticker(sticker) },
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        item { Spacer(Modifier.height(18.dp)) }
    }

    if (showCreateSheet) {
        CreateStickerSheet(
            photoUri = pendingPhotoUri,
            onDismiss = { showCreateSheet = false },
            onCreate = { name, emoji, shape, accentHex ->
                val uri = pendingPhotoUri
                if (uri != null) {
                    onImportPhotoSticker(uri, name, emoji, shape, accentHex)
                } else {
                    onCreateEmojiSticker(name, emoji, shape, accentHex)
                }
                showCreateSheet = false
            },
        )
    }
}

@Composable
private fun StickerLibraryCard(
    sticker: StickerEntity,
    modifier: Modifier = Modifier,
    onPin: () -> Unit,
    onDelete: () -> Unit,
) {
    val accent = parseHexColor(sticker.accentHex, MaterialTheme.colorScheme.primary)
    val shape = when (sticker.shape) {
        "CIRCLE" -> CircleShape
        "BADGE" -> RoundedCornerShape(10.dp)
        else -> RoundedCornerShape(18.dp)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = shape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(2.dp, accent),
                    modifier = Modifier
                        .size(64.dp)
                        .align(Alignment.Center),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        val file = sticker.imagePath?.let { File(it) }
                        if (file != null && file.exists()) {
                            AsyncImage(
                                model = file,
                                contentDescription = sticker.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(shape),
                            )
                        } else {
                            Text(sticker.emoji, fontSize = 30.sp)
                        }
                    }
                }
                if (!sticker.isBuiltIn) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.align(Alignment.TopEnd),
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete ${sticker.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Text(
                text = sticker.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                fontWeight = FontWeight.SemiBold,
            )

            OutlinedButton(
                onClick = onPin,
                modifier = Modifier.fillMaxWidth().testTag("pin_sticker_${sticker.id}"),
            ) {
                Icon(Icons.Default.PushPin, contentDescription = null, modifier = Modifier.size(16.dp), tint = accent)
                Spacer(Modifier.width(5.dp))
                Text("Pin 360°", color = accent)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateStickerSheet(
    photoUri: Uri?,
    onDismiss: () -> Unit,
    onCreate: (name: String, emoji: String, shape: String, accentHex: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("✨") }
    var shape by remember { mutableStateOf("CIRCLE") }
    var accentHex by remember { mutableStateOf("#22D3EE") }

    val colorChoices = listOf("#22D3EE", "#FFB547", "#FF4D5E", "#22C58B", "#C084FC")
    val quickEmojis = listOf("✨", "🔥", "☕", "🎉", "😂", "🤩", "📍", "❤️")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (photoUri != null) "Create Photo Sticker" else "Create Emoji Sticker",
                style = MaterialTheme.typography.headlineSmall,
            )

            if (photoUri != null) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    AsyncImage(
                        model = photoUri,
                        contentDescription = "Selected custom sticker photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(88.dp)
                            .clip(if (shape == "CIRCLE") CircleShape else RoundedCornerShape(18.dp)),
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Sticker Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Badge Emoji", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                quickEmojis.forEach { candidate ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (emoji == candidate) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { emoji = candidate },
                    ) {
                        Text(candidate, fontSize = 20.sp, modifier = Modifier.padding(8.dp))
                    }
                }
            }

            Text("Frame Shape", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("CIRCLE" to "Circle", "SQUIRCLE" to "Squircle", "BADGE" to "Badge").forEach { (key, label) ->
                    FilterChip(selected = shape == key, onClick = { shape = key }, label = { Text(label) })
                }
            }

            Text("Border Accent", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                colorChoices.forEach { hex ->
                    val color = parseHexColor(hex, Color.Cyan)
                    Surface(
                        shape = CircleShape,
                        color = color,
                        border = if (accentHex == hex) BorderStroke(3.dp, Color.White) else null,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable { accentHex = hex },
                    ) {}
                }
            }

            Button(
                onClick = { onCreate(name.ifBlank { "My Sticker" }, emoji, shape, accentHex) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Save Sticker")
            }
        }
    }
}
