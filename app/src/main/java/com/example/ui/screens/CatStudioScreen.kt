package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.BodyShape
import com.example.model.CatAnimState
import com.example.model.CatProfile
import com.example.model.EarType
import com.example.model.FurPattern
import com.example.model.OutfitId
import com.example.model.TailType
import com.example.ui.game.drawModularCat
import com.example.ui.game.parseHexColor
import com.example.ui.theme.BerryCoral
import com.example.ui.theme.DeepPlumInk
import com.example.ui.theme.MintTurf
import com.example.ui.theme.SunnyMarigold
import com.example.ui.theme.WonderCream
import kotlinx.coroutines.delay

private val COAT_SWATCHES = listOf(
    "#FF9F1C", "#FF4D6D", "#FFFFFF", "#333344",
    "#6C4AB6", "#2EC4B6", "#3A86FF", "#FFB703",
    "#F4A261", "#FFE5B4", "#FF8FA3", "#8D99AE",
)

private val EYE_SWATCHES = listOf(
    "#2EC4B6", "#3A86FF", "#FFB703", "#FF4D6D", "#06D6A0", "#9B5DE5",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatStudioScreen(
    savedCats: List<CatProfile>,
    activeCat: CatProfile,
    statusBanner: String?,
    onSaveCat: (CatProfile) -> Unit,
    onSelectCat: (CatProfile) -> Unit,
    onDeleteCat: (String) -> Unit,
    onClearBanner: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draftCat by remember(activeCat.id) { mutableStateOf(activeCat) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var previewAnim by remember { mutableStateOf(CatAnimState.IDLE) }
    var animClock by remember { mutableFloatStateOf(0f) }

    val tabs = listOf("Ears", "Tail", "Fur", "Shape", "Colors", "Outfit")

    LaunchedEffect(Unit) {
        while (true) {
            animClock += 0.016f
            delay(16)
        }
    }

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            delay(2800)
            onClearBanner()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WonderCream)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp).testTag("studio_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = DeepPlumInk)
                }
                Text(
                    text = "Cat Studio",
                    style = MaterialTheme.typography.headlineLarge,
                    color = DeepPlumInk,
                )
            }

            if (statusBanner != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MintTurf.copy(alpha = 0.2f),
                ) {
                    Text(
                        text = statusBanner,
                        style = MaterialTheme.typography.labelLarge,
                        color = DeepPlumInk,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        draftCat = draftCat.copy(
                            earType = EarType.entries.random().name,
                            tailType = TailType.entries.random().name,
                            furPattern = FurPattern.entries.random().name,
                            bodyShape = BodyShape.entries.random().name,
                            primaryColorHex = COAT_SWATCHES.random(),
                            secondaryColorHex = COAT_SWATCHES.random(),
                            eyeColorHex = EYE_SWATCHES.random(),
                            outfitId = OutfitId.entries.random().name,
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SunnyMarigold,
                        contentColor = DeepPlumInk,
                    ),
                    modifier = Modifier.height(48.dp).testTag("randomize_cat_button"),
                ) {
                    Icon(Icons.Rounded.Casino, "Randomize cat")
                    Spacer(Modifier.width(6.dp))
                    Text("Surprise")
                }

                Button(
                    onClick = {
                        draftCat = CatProfile.PRESET_CATS.random().copy(id = "", name = "NewCat")
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = DeepPlumInk,
                    ),
                    modifier = Modifier.height(48.dp).testTag("new_cat_slot_button"),
                ) {
                    Icon(Icons.Rounded.Add, "New cat")
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }

                Button(
                    onClick = { onSaveCat(draftCat) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BerryCoral,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier.height(48.dp).testTag("save_cat_button"),
                ) {
                    Icon(Icons.Rounded.Check, "Save & Equip")
                    Spacer(Modifier.width(6.dp))
                    Text("Save & Equip")
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Left Live Stage & Saved Loadouts
            Surface(
                modifier = Modifier
                    .weight(0.85f)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    OutlinedTextField(
                        value = draftCat.name,
                        onValueChange = { input -> draftCat = draftCat.copy(name = input.take(20)) },
                        label = { Text("Cat Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cat_name_input"),
                    )

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clickable {
                                val states = listOf(
                                    CatAnimState.IDLE,
                                    CatAnimState.RUN,
                                    CatAnimState.SPRINT,
                                    CatAnimState.JUMP,
                                    CatAnimState.GOAL,
                                )
                                val next = (states.indexOf(previewAnim) + 1) % states.size
                                previewAnim = states[next]
                            }
                    ) {
                        drawRoundRect(
                            color = MintTurf.copy(alpha = 0.25f),
                            topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.14f, size.height * 0.80f),
                            size = androidx.compose.ui.geometry.Size(size.width * 0.72f, 16f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f),
                        )
                        drawModularCat(
                            cat = draftCat,
                            centerX = size.width / 2f,
                            bottomY = size.height * 0.81f,
                            scale = 2.65f,
                            facingRight = true,
                            animState = previewAnim,
                            animTime = animClock,
                        )
                    }

                    Text(
                        text = "Pose: ${previewAnim.name} (tap cat to cycle)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (savedCats.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp),
                        ) {
                            items(savedCats, key = { it.id }) { cat ->
                                val isCurrent = cat.id == draftCat.id
                                Surface(
                                    onClick = {
                                        draftCat = cat
                                        onSelectCat(cat)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isCurrent) BerryCoral.copy(alpha = 0.15f) else WonderCream,
                                    border = BorderStroke(
                                        width = if (isCurrent) 2.dp else 1.dp,
                                        color = if (isCurrent) BerryCoral else MaterialTheme.colorScheme.outline,
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = cat.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = DeepPlumInk,
                                        )
                                        if (savedCats.size > 1) {
                                            Spacer(Modifier.width(4.dp))
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete ${cat.name}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clickable { onDeleteCat(cat.id) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Right Modular Part Picker
            Surface(
                modifier = Modifier
                    .weight(1.3f)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    ScrollableTabRow(
                        selectedTabIndex = selectedTab,
                        edgePadding = 12.dp,
                        containerColor = Color.Transparent,
                    ) {
                        tabs.forEachIndexed { idx, title ->
                            Tab(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                text = {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (selectedTab == idx) BerryCoral else DeepPlumInk,
                                    )
                                },
                                modifier = Modifier.testTag("studio_tab_${title.lowercase()}"),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    ) {
                        when (selectedTab) {
                            0 -> {
                                Text("Ear Style", style = MaterialTheme.typography.titleLarge, color = DeepPlumInk)
                                Spacer(Modifier.height(10.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    EarType.entries.forEach { ear ->
                                        val selected = draftCat.earEnum() == ear
                                        FilterChip(
                                            selected = selected,
                                            onClick = { draftCat = draftCat.copy(earType = ear.name) },
                                            label = { Text(ear.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = BerryCoral,
                                                selectedLabelColor = Color.White,
                                            ),
                                        )
                                    }
                                }
                            }

                            1 -> {
                                Text("Tail Style", style = MaterialTheme.typography.titleLarge, color = DeepPlumInk)
                                Spacer(Modifier.height(10.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    TailType.entries.forEach { tail ->
                                        val selected = draftCat.tailEnum() == tail
                                        FilterChip(
                                            selected = selected,
                                            onClick = { draftCat = draftCat.copy(tailType = tail.name) },
                                            label = { Text(tail.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = BerryCoral,
                                                selectedLabelColor = Color.White,
                                            ),
                                        )
                                    }
                                }
                            }

                            2 -> {
                                Text("Fur Pattern", style = MaterialTheme.typography.titleLarge, color = DeepPlumInk)
                                Spacer(Modifier.height(10.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    FurPattern.entries.forEach { fur ->
                                        val selected = draftCat.furEnum() == fur
                                        FilterChip(
                                            selected = selected,
                                            onClick = { draftCat = draftCat.copy(furPattern = fur.name) },
                                            label = { Text(fur.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = BerryCoral,
                                                selectedLabelColor = Color.White,
                                            ),
                                        )
                                    }
                                }
                            }

                            3 -> {
                                Text("Body Shape", style = MaterialTheme.typography.titleLarge, color = DeepPlumInk)
                                Spacer(Modifier.height(10.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    BodyShape.entries.forEach { shape ->
                                        val selected = draftCat.shapeEnum() == shape
                                        FilterChip(
                                            selected = selected,
                                            onClick = { draftCat = draftCat.copy(bodyShape = shape.name) },
                                            label = { Text(shape.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = BerryCoral,
                                                selectedLabelColor = Color.White,
                                            ),
                                        )
                                    }
                                }
                            }

                            4 -> {
                                Text("Primary Coat Color", style = MaterialTheme.typography.titleMedium, color = DeepPlumInk)
                                Spacer(Modifier.height(8.dp))
                                ColorSwatchRow(
                                    swatches = COAT_SWATCHES,
                                    selectedHex = draftCat.primaryColorHex,
                                    onSelect = { hex -> draftCat = draftCat.copy(primaryColorHex = hex) },
                                )
                                Spacer(Modifier.height(14.dp))
                                Text("Secondary Markings", style = MaterialTheme.typography.titleMedium, color = DeepPlumInk)
                                Spacer(Modifier.height(8.dp))
                                ColorSwatchRow(
                                    swatches = COAT_SWATCHES,
                                    selectedHex = draftCat.secondaryColorHex,
                                    onSelect = { hex -> draftCat = draftCat.copy(secondaryColorHex = hex) },
                                )
                                Spacer(Modifier.height(14.dp))
                                Text("Eye Color", style = MaterialTheme.typography.titleMedium, color = DeepPlumInk)
                                Spacer(Modifier.height(8.dp))
                                ColorSwatchRow(
                                    swatches = EYE_SWATCHES,
                                    selectedHex = draftCat.eyeColorHex,
                                    onSelect = { hex -> draftCat = draftCat.copy(eyeColorHex = hex) },
                                )
                            }

                            5 -> {
                                Text("Wonder Outfit & Hat", style = MaterialTheme.typography.titleLarge, color = DeepPlumInk)
                                Spacer(Modifier.height(10.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutfitId.entries.forEach { outfit ->
                                        val selected = draftCat.outfitEnum() == outfit
                                        FilterChip(
                                            selected = selected,
                                            onClick = { draftCat = draftCat.copy(outfitId = outfit.name) },
                                            label = { Text(outfit.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = BerryCoral,
                                                selectedLabelColor = Color.White,
                                            ),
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSwatchRow(
    swatches: List<String>,
    selectedHex: String,
    onSelect: (String) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        swatches.forEach { hex ->
            val selected = hex.equals(selectedHex, ignoreCase = true)
            Surface(
                onClick = { onSelect(hex) },
                shape = CircleShape,
                color = parseHexColor(hex),
                border = BorderStroke(
                    width = if (selected) 3.5.dp else 1.5.dp,
                    color = if (selected) BerryCoral else DeepPlumInk.copy(alpha = 0.35f),
                ),
                modifier = Modifier.size(44.dp),
            ) {
                if (selected) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected color $hex",
                            tint = if (hex == "#FFFFFF" || hex == "#FFE5B4") DeepPlumInk else Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}
