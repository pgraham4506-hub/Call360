package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.StudioSettings
import com.example.data.SupportLinkEntity
import com.example.ui.theme.CoffeeAmber
import com.example.ui.theme.CoffeeAmberContainer
import com.example.ui.theme.CoffeeAmberOnContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplashSupportScreen(
    settings: StudioSettings,
    supportLinks: List<SupportLinkEntity>,
    onEnterStudio: () -> Unit,
    onSaveCreatorProfile: (name: String, bio: String, showSplash: Boolean) -> Unit,
    onSaveSupportLink: (SupportLinkEntity) -> Unit,
    onDeleteSupportLink: (Long) -> Unit,
    onNotify: (String) -> Unit,
) {
    val context = LocalContext.current
    var showEditSheet by remember { mutableStateOf(false) }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_splash_hero)
    } else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AsyncImage(
            model = R.drawable.img_splash_hero,
            contentDescription = "SphereCast 360 camera splash backdrop",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // Cinematic dark gradient veil for razor-sharp typography legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                        0.32f to MaterialTheme.colorScheme.background.copy(alpha = 0.25f),
                        0.58f to MaterialTheme.colorScheme.background.copy(alpha = 0.80f),
                        1f to MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .widthIn(max = 560.dp)
                .align(Alignment.Center),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar: brand badge + edit creator links
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "OFQ/1.0 • 4K60 360°",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                IconButton(
                    onClick = { showEditSheet = true },
                    modifier = Modifier.testTag("edit_coffee_links_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit creator coffee links",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Spacer(Modifier.height(140.dp))

            // Hero identity & creator coffee card
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "SphereCast",
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = settings.creatorBio,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))

                // Spec pill strip
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SplashFeaturePill(icon = Icons.Default.Videocam, text = "Any 360° Brand")
                    SplashFeaturePill(icon = Icons.Default.Lock, text = "E2EE")
                }

                Spacer(Modifier.height(22.dp))

                // Shout Me a Coffee Links Card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, CoffeeAmber.copy(alpha = 0.40f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = CoffeeAmberContainer,
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Coffee,
                                            contentDescription = null,
                                            tint = CoffeeAmber,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Shout Me a Coffee",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = CoffeeAmberOnContainer,
                                    )
                                    Text(
                                        text = "By ${settings.creatorName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            TextButton(
                                onClick = { showEditSheet = true },
                                modifier = Modifier.testTag("manage_links_text_button"),
                            ) {
                                Text("Customize", color = CoffeeAmber)
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        val enabledLinks = supportLinks.filter { it.isEnabled }
                        if (enabledLinks.isEmpty()) {
                            Text(
                                text = "Add your Buy Me a Coffee, Ko-fi, or PayPal link to let viewers support your streams.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                enabledLinks.forEach { link ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                val safeUrl = if (link.url.startsWith("http://") || link.url.startsWith("https://")) {
                                                    link.url
                                                } else {
                                                    "https://${link.url}"
                                                }
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)))
                                                }.onFailure {
                                                    onNotify("Could not open link: $safeUrl")
                                                }
                                            }
                                            .testTag("support_link_${link.id}"),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Icon(
                                                    imageVector = when (link.platform) {
                                                        "BUY_ME_A_COFFEE" -> Icons.Default.Coffee
                                                        "KOFI" -> Icons.Default.Favorite
                                                        else -> Icons.Default.Link
                                                    },
                                                    contentDescription = null,
                                                    tint = CoffeeAmber,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Column {
                                                    Text(
                                                        text = link.label,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = link.handle.ifBlank { link.url },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = "Open ${link.label}",
                                                tint = CoffeeAmber.copy(alpha = 0.9f),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                Button(
                    onClick = onEnterStudio,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("enter_studio_button"),
                ) {
                    Text(
                        text = "Enter 360° Live Studio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }

    if (showEditSheet) {
        EditCoffeeLinksSheet(
            settings = settings,
            links = supportLinks,
            onDismiss = { showEditSheet = false },
            onSaveProfile = onSaveCreatorProfile,
            onSaveLink = onSaveSupportLink,
            onDeleteLink = onDeleteSupportLink,
        )
    }
}

@Composable
private fun SplashFeaturePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditCoffeeLinksSheet(
    settings: StudioSettings,
    links: List<SupportLinkEntity>,
    onDismiss: () -> Unit,
    onSaveProfile: (name: String, bio: String, showSplash: Boolean) -> Unit,
    onSaveLink: (SupportLinkEntity) -> Unit,
    onDeleteLink: (Long) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(settings.creatorName) { mutableStateOf(settings.creatorName) }
    var bio by remember(settings.creatorBio) { mutableStateOf(settings.creatorBio) }
    var showOnLaunch by remember(settings.showSplashOnLaunch) { mutableStateOf(settings.showSplashOnLaunch) }

    var newLabel by remember { mutableStateOf("") }
    var newUrl by remember { mutableStateOf("") }
    var newPlatform by remember { mutableStateOf("BUY_ME_A_COFFEE") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Creator Splash & Coffee Links",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it },
                label = { Text("Splash Tagline / Bio") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Show splash page on app launch", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = showOnLaunch, onCheckedChange = { showOnLaunch = it })
            }

            Button(
                onClick = { onSaveProfile(name, bio, showOnLaunch) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Save Profile Settings")
            }

            Spacer(Modifier.height(4.dp))
            Text("Saved Tip / Coffee Links", style = MaterialTheme.typography.titleSmall)

            links.forEach { link ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(link.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                link.url,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onDeleteLink(link.id) }) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Delete ${link.label}",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Text("Add New Coffee / Tip Link", style = MaterialTheme.typography.titleSmall)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("BUY_ME_A_COFFEE" to "Coffee", "KOFI" to "Ko-fi", "PAYPAL" to "PayPal", "CUSTOM" to "Link").forEach { (key, label) ->
                    FilterChip(
                        selected = newPlatform == key,
                        onClick = { newPlatform = key },
                        label = { Text(label) },
                    )
                }
            }

            OutlinedTextField(
                value = newLabel,
                onValueChange = { newLabel = it },
                label = { Text("Button Label (e.g. Shout Me a Flat White)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = newUrl,
                onValueChange = { newUrl = it },
                label = { Text("URL (e.g. https://buymeacoffee.com/you)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedButton(
                onClick = {
                    if (newLabel.isNotBlank() && newUrl.isNotBlank()) {
                        val cleanedUrl = if (newUrl.startsWith("http")) newUrl.trim() else "https://${newUrl.trim()}"
                        onSaveLink(
                            SupportLinkEntity(
                                label = newLabel.trim(),
                                handle = cleanedUrl.removePrefix("https://").removePrefix("http://"),
                                url = cleanedUrl,
                                platform = newPlatform,
                                sortOrder = links.size,
                            ),
                        )
                        newLabel = ""
                        newUrl = ""
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Support Link")
            }
        }
    }
}
