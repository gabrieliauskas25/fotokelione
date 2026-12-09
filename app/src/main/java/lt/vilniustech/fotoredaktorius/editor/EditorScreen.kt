package lt.vilniustech.fotoredaktorius.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import lt.vilniustech.fotoredaktorius.PALETTE
import lt.vilniustech.fotoredaktorius.PhotoViewModel
import lt.vilniustech.fotoredaktorius.Tool
import kotlin.math.min

/*
 * ============================================================================
 *  EditorScreen.kt – REDAKTORIUS
 * ============================================================================
 *  Viršuje: atgal, IŠSAUGOTI, SIŲSTI EL. PAŠTU.
 *  Viduryje: PhotoCanvas – nuotrauka su pakeitimais; čia piešiama pirštu
 *            ir tempiami elementai (pointerInput).
 *  Apačioje: ToolPanel – įrankiai (piešti, perkelti, objektas, tekstas,
 *            rėmelis, filtras, AI), spalvų paletė, storio ir dydžio slankikliai.
 *  AiDialog – nurodymas AI (pvz. „uždėk raudoną nosį“).
 * ============================================================================
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(vm: PhotoViewModel) {
    val context = LocalContext.current
    val base = vm.filteredPhoto() ?: return                // nuotrauka su pasirinktu filtru
    val image = remember(base) { base.asImageBitmap() }
    val stickers = remember { Stickers.load(context) }      // objektų paveiksliukai
    val textMeasurer = rememberTextMeasurer()               // reikalingas tekstui piešti
    var showTextDialog by rememberSaveable { mutableStateOf(false) }
    var showAiDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Redaktorius") },
                navigationIcon = {
                    IconButton(onClick = vm::backToCamera) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Nauja nuotrauka")
                    }
                },
                actions = {
                    IconButton(onClick = vm::save) {
                        Icon(Icons.Filled.Save, contentDescription = "Išsaugoti")
                    }
                    IconButton(onClick = { vm.send(context) }) {
                        Icon(Icons.Filled.Email, contentDescription = "Siųsti el. paštu")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            PhotoCanvas(vm, image, stickers, textMeasurer, Modifier.weight(1f).fillMaxWidth())
            ToolPanel(vm, onAddText = { showTextDialog = true }, onAi = { showAiDialog = true })
        }
    }

    if (showAiDialog) {
        AiDialog(
            onDismiss = { showAiDialog = false },
            onSend = {
                vm.editWithAi(it)
                showAiDialog = false
            },
        )
    }

    if (showTextDialog) {
        TextDialog(
            onDismiss = { showTextDialog = false },
            onAdd = {
                vm.addText(it)
                showTextDialog = false
            },
        )
    }
}

/**
 * Nuotrauka su pakeitimais.
 * Nuotrauka sumažinama, kad tilptų (scale), ir centruojama (offset).
 * toImage() paverčia piršto vietą ekrane į nuotraukos pikselius.
 */
@Composable
private fun PhotoCanvas(
    vm: PhotoViewModel,
    image: ImageBitmap,
    stickers: Map<StickerType, ImageBitmap>,
    textMeasurer: TextMeasurer,
    modifier: Modifier,
) {
    BoxWithConstraints(
        modifier
            .background(Color.Black)
            .clipToBounds(),
    ) {
        val canvasWidth = constraints.maxWidth.toFloat()
        val canvasHeight = constraints.maxHeight.toFloat()
        val scale = min(canvasWidth / image.width, canvasHeight / image.height)
        val offset = Offset((canvasWidth - image.width * scale) / 2, (canvasHeight - image.height * scale) / 2)
        fun toImage(point: Offset): Offset = (point - offset) / scale

        Canvas(
            Modifier
                .fillMaxSize()
                // TEMPIMAS PIRŠTU: piešimas arba elemento perkėlimas
                .pointerInput(vm.tool, scale, offset) {
                    detectDragGestures(
                        onDragStart = { vm.onDragStart(toImage(it)) },
                        onDragEnd = vm::onDragEnd,
                        onDragCancel = vm::onDragEnd,
                    ) { change, dragAmount ->
                        change.consume()
                        vm.onDrag(toImage(change.position), dragAmount / scale)
                    }
                }
                // PASPAUDIMAS: pažymėti elementą
                .pointerInput(vm.tool, scale, offset) {
                    detectTapGestures { vm.onTap(toImage(it)) }
                },
        ) {
            // perkeliame ir sumažiname – toliau piešiame nuotraukos pikseliais
            withTransform({
                translate(offset.x, offset.y)
                scale(scale, scale, pivot = Offset.Zero)
            }) {
                clipRect(0f, 0f, image.width.toFloat(), image.height.toFloat()) {
                    drawImage(image)
                    drawEdits(vm.state, stickers, textMeasurer, vm.selection, selectionStroke = 2.dp.toPx() / scale)
                }
            }
        }

        // Kol laukiame AI – permatomas sluoksnis su sukučiu
        if (vm.aiBusy) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f)),
            ) {
                CircularProgressIndicator()
                Text("AI redaguoja nuotrauką…", color = Color.White, modifier = Modifier.padding(top = 12.dp))
            }
        }

        // Užuomina, ką daryti
        Text(
            if (vm.tool == Tool.DRAW) "Vedžiokite pirštu – piešiama" else "Paspauskite ir tempkite elementą",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(8.dp)
                .background(Color.Black.copy(alpha = 0.5f), MaterialTheme.shapes.small)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** Įrankių juosta apačioje. */
@Composable
private fun ToolPanel(vm: PhotoViewModel, onAddText: () -> Unit, onAi: () -> Unit) {
    var stickerMenu by remember { mutableStateOf(false) }
    var filterMenu by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // ---------- ĮRANKIAI ----------
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            FilterChip(
                selected = vm.tool == Tool.DRAW,
                onClick = { vm.tool = Tool.DRAW },
                label = { Text("Piešti") },
                leadingIcon = { Icon(Icons.Filled.Brush, contentDescription = null) },
            )
            FilterChip(
                selected = vm.tool == Tool.MOVE,
                onClick = { vm.tool = Tool.MOVE },
                label = { Text("Perkelti") },
                leadingIcon = { Icon(Icons.Filled.OpenWith, contentDescription = null) },
            )
            Box {
                AssistChip(
                    onClick = { stickerMenu = true },
                    label = { Text("Objektas") },
                    leadingIcon = { Icon(Icons.Filled.Face, contentDescription = null) },
                )
                DropdownMenu(expanded = stickerMenu, onDismissRequest = { stickerMenu = false }) {
                    StickerType.entries.forEach { type ->
                        DropdownMenuItem(text = { Text(type.label) }, onClick = {
                            vm.addSticker(type)
                            stickerMenu = false
                        })
                    }
                }
            }
            AssistChip(
                onClick = onAddText,
                label = { Text("Tekstas") },
                leadingIcon = { Icon(Icons.Filled.TextFields, contentDescription = null) },
            )
            AssistChip(
                onClick = vm::toggleFrame,
                label = { Text(if (vm.state.frame == null) "Rėmelis" else "Nuimti rėmelį") },
                leadingIcon = { Icon(Icons.Filled.CropFree, contentDescription = null) },
            )
            Box {
                AssistChip(
                    onClick = { filterMenu = true },
                    label = { Text(vm.state.filter.label) },
                    leadingIcon = { Icon(Icons.Filled.FilterVintage, contentDescription = null) },
                )
                DropdownMenu(expanded = filterMenu, onDismissRequest = { filterMenu = false }) {
                    PhotoFilter.entries.forEach { filter ->
                        DropdownMenuItem(text = { Text(filter.label) }, onClick = {
                            vm.setFilter(filter)
                            filterMenu = false
                        })
                    }
                }
            }
            // AI REDAGAVIMAS
            AssistChip(
                onClick = onAi,
                enabled = !vm.aiBusy,
                label = { Text("AI") },
                leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null) },
            )
            if (vm.selection != null) {
                AssistChip(
                    onClick = vm::deleteSelected,
                    label = { Text("Ištrinti") },
                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                )
            }
        }

        // ---------- SPALVOS ----------
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
        ) {
            PALETTE.forEach { c ->
                val selected = c == vm.color
                Box(
                    Modifier
                        .size(if (selected) 34.dp else 30.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                        .clickable(onClickLabel = "Pasirinkti spalvą") { vm.chooseColor(c) },
                )
            }
        }

        // ---------- STORIS IR DYDIS ----------
        LabeledSlider(
            label = "Storis",
            value = vm.lineWidthFraction,
            onChange = vm::setLineWidthFraction,
        )
        LabeledSlider(
            label = "Dydis",
            value = vm.sizeFraction,
            enabled = vm.selection != null, // dydis keičiamas tik pažymėtam elementui
            onChange = vm::setSizeFraction,
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    onChange: (Float) -> Unit,
    enabled: Boolean = true,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(52.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            enabled = enabled,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Dialogas sveikinimo tekstui įvesti. */
@Composable
private fun TextDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("Linksmų švenčių!") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sveikinimo tekstas") },
        text = {
            OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true)
        },
        confirmButton = { TextButton(onClick = { onAdd(text) }) { Text("Pridėti") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Atšaukti") } },
    )
}

/** Paruošti AI nurodymai (užduoties variantai). Paspaudus – įrašomi į lauką. */
private val AI_PRESETS = listOf(
    "Raudona nosis" to "Edit image 0: add a funny red clown nose to the person's face. Keep everything else unchanged.",
    "Akiniai" to "Edit image 0: put stylish black sunglasses on the person's face. Keep everything else unchanged.",
    "Suliet veidą" to "Edit image 0: strongly blur the person's face to anonymize it. Keep everything else unchanged.",
    "Knyga rankoje" to "Edit image 0: put an open book in the person's hand. Keep everything else unchanged.",
    "Švarkas" to "Edit image 0: dress the person in an elegant dark blazer. Keep everything else unchanged.",
)

/** Dialogas AI redagavimui: pasirinkti paruoštą nurodymą arba parašyti savo. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AiDialog(onDismiss: () -> Unit, onSend: (String) -> Unit) {
    var instruction by rememberSaveable { mutableStateOf(AI_PRESETS.first().second) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null) },
        title = { Text("Redaguoti su AI") },
        text = {
            Column {
                Text("Pasirinkite arba parašykite, kaip pakeisti nuotrauką:", style = MaterialTheme.typography.bodyMedium)
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    AI_PRESETS.forEach { (label, prompt) ->
                        FilterChip(
                            selected = instruction == prompt,
                            onClick = { instruction = prompt },
                            label = { Text(label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = instruction,
                    onValueChange = { instruction = it },
                    label = { Text("Nurodymas AI") },
                    minLines = 3,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSend(instruction) }, enabled = instruction.isNotBlank()) { Text("Siųsti") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Atšaukti") } },
    )
}
