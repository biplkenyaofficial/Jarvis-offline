package dev.jarvis.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.jarvis.core.memory.ChatMessage
import dev.jarvis.core.memory.ChatThread
import dev.jarvis.core.memory.VoiceTrigger
import dev.jarvis.inference.ModelStatus
import dev.jarvis.voice.VoicePhase
import dev.jarvis.voice.VoiceStatus
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Background = Color(0xFF131314)
private val Surface = Color(0xFF1E1F20)
private val Primary = Color(0xFFE3E3E3)
private val Muted = Color(0xFF9AA0A6)
private val Blue = Color(0xFF4285F4)
private val Violet = Color(0xFF9B72CB)
private val Pink = Color(0xFFD96570)
private val Accent = Brush.linearGradient(listOf(Blue, Violet, Pink))

@Composable
fun JarvisScreen(
    modelStatus: ModelStatus,
    messages: List<ChatMessage>,
    threads: List<ChatThread>,
    triggers: List<VoiceTrigger>,
    voiceStatus: VoiceStatus,
    voiceNames: List<String>,
    selectedVoice: String?,
    speechRate: Float,
    speechPitch: Float,
    onPickModel: () -> Unit,
    onSend: (String) -> Unit,
    onThreadSelected: (String) -> Unit,
    onNewChat: () -> Unit,
    onConfigureVoice: (Float, Float, String?) -> Unit,
    onSaveTrigger: (String, String) -> Unit,
    onDeleteTrigger: (String) -> Unit,
    onMic: () -> Unit,
    onStartLive: () -> Unit,
    onStopLive: () -> Unit,
    onMute: () -> Unit,
    onVoiceSelected: (String?) -> Unit
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var liveMode by remember { mutableStateOf(false) }
    val statusText = if (modelStatus.ready) modelStatus.name ?: "Local model" else "No model"

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Blue,
            secondary = Violet,
            background = Background,
            surface = Surface,
            onPrimary = Color.White,
            onBackground = Primary,
            onSurface = Primary
        )
    ) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(
                    drawerContainerColor = Background,
                    drawerContentColor = Primary,
                    modifier = Modifier.fillMaxWidth(0.88f)
                ) {
                    DrawerContent(
                        modelStatus = modelStatus,
                        threads = threads,
                        triggers = triggers,
                        voiceNames = voiceNames,
                        selectedVoice = selectedVoice,
                        speechRate = speechRate,
                        speechPitch = speechPitch,
                        onPickModel = onPickModel,
                        onThreadSelected = { id ->
                            onThreadSelected(id)
                            scope.launch { drawerState.close() }
                        },
                        onNewChat = {
                            onNewChat()
                            scope.launch { drawerState.close() }
                        },
                        onConfigureVoice = onConfigureVoice,
                        onSaveTrigger = onSaveTrigger,
                        onDeleteTrigger = onDeleteTrigger
                    )
                }
            },
            scrimColor = Color.Black.copy(alpha = 0.62f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Background)
                    .imePadding()
                    .padding(WindowInsets.navigationBars.asPaddingValues())
            ) {
                TopBar(
                    isReady = modelStatus.ready,
                    modelName = statusText,
                    onMenu = { scope.launch { drawerState.open() } }
                )
                if (messages.isEmpty()) {
                    EmptyState(modifier = Modifier.weight(1f), onQuickAction = { action ->
                        if (action == "Local models") scope.launch { drawerState.open() }
                        else onSend(action)
                    })
                } else {
                    ChatStream(messages = messages, modelReady = modelStatus.ready, modifier = Modifier.weight(1f))
                }
                Composer(
                    onSend = onSend,
                    onMic = onMic,
                    onLive = {
                        liveMode = true
                        onStartLive()
                    }
                )
                Text(
                    "Fully offline • SQLite memory active",
                    color = Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp, bottom = 10.dp)
                )
            }
        }
        if (liveMode) {
            LiveOverlay(
                status = voiceStatus,
                selectedVoice = selectedVoice,
                onClose = {
                    liveMode = false
                    onStopLive()
                },
                onMute = onMute,
                voiceNames = voiceNames,
                onVoiceSelected = onVoiceSelected
            )
        }
    }
}

@Composable
private fun TopBar(isReady: Boolean, modelName: String, onMenu: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("☰", color = Primary, fontSize = 23.sp, modifier = Modifier.clickable(onClick = onMenu).padding(8.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text("JARVIS", color = Primary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.padding(end = 5.dp).size(6.dp).clip(CircleShape)
                        .background(if (isReady) Color(0xFF81C995) else Color(0xFFFFC266))
                )
                Text("OFFLINE", color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            modelName,
            color = Primary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clip(CircleShape).background(Surface).padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier, onQuickAction: (String) -> Unit) {
    val actions = listOf("Set an alarm", "Draft email", "Drop my needle", "Local models")
    Column(
        modifier = modifier.fillMaxSize().padding(bottom = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Sparkle(Modifier.size(62.dp))
        Spacer(Modifier.height(20.dp))
        Text("How can I help, Bradley?", color = Primary, fontSize = 28.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(28.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            actions.forEach { action ->
                Text(
                    action,
                    color = Primary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(end = 8.dp).clip(CircleShape)
                        .background(Surface).clickable { onQuickAction(action) }
                        .padding(horizontal = 15.dp, vertical = 11.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatStream(messages: List<ChatMessage>, modelReady: Boolean, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        items(messages, key = { it.id }) { message ->
            if (message.role == "user") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        message.content,
                        color = Primary,
                        fontSize = 15.sp,
                        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Surface)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier.padding(top = 5.dp, end = 10.dp).size(7.dp).clip(CircleShape)
                            .background(Blue)
                    )
                    Column {
                        Text(message.content, color = Primary, fontSize = 16.sp, lineHeight = 24.sp)
                        if (message.content.startsWith("Opening the clock") ||
                            message.content.startsWith("Opening your email")
                        ) {
                            Text(
                                if (message.content.startsWith("Opening the clock")) "ALARM" else "EMAIL",
                                color = Blue,
                                fontSize = 10.sp,
                                letterSpacing = 1.2.sp,
                                modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(8.dp))
                                    .background(Surface).padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        if (!modelReady && message.content.startsWith("I'm in intent-only")) {
                            Text("INTENT-ONLY MODE", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Composer(onSend: (String) -> Unit, onMic: () -> Unit, onLive: () -> Unit) {
    var text by remember { mutableStateOf("") }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).clip(RoundedCornerShape(30.dp))
            .background(Surface).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("🎙", fontSize = 17.sp, modifier = Modifier.clickable(onClick = onMic).padding(horizontal = 8.dp))
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.weight(1f).padding(horizontal = 7.dp),
            textStyle = TextStyle(color = Primary, fontSize = 15.sp),
            singleLine = true,
            decorationBox = { inner ->
                Box {
                    if (text.isEmpty()) Text("Ask Jarvis offline...", color = Muted, fontSize = 15.sp)
                    inner()
                }
            },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Send),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = {
                if (text.isNotBlank()) onSend(text.trim())
                text = ""
            })
        )
        if (text.isNotBlank()) {
            Text("➤", color = Blue, fontSize = 20.sp, modifier = Modifier.clickable {
                onSend(text.trim())
                text = ""
            }.padding(7.dp))
        } else {
            Box(
                modifier = Modifier.size(42.dp).clip(CircleShape).background(Accent).clickable(onClick = onLive),
                contentAlignment = Alignment.Center
            ) {
                Waveform(Modifier.size(22.dp), Color.White)
            }
        }
    }
}

@Composable
private fun DrawerContent(
    modelStatus: ModelStatus,
    threads: List<ChatThread>,
    triggers: List<VoiceTrigger>,
    voiceNames: List<String>,
    selectedVoice: String?,
    speechRate: Float,
    speechPitch: Float,
    onPickModel: () -> Unit,
    onThreadSelected: (String) -> Unit,
    onNewChat: () -> Unit,
    onConfigureVoice: (Float, Float, String?) -> Unit,
    onSaveTrigger: (String, String) -> Unit,
    onDeleteTrigger: (String) -> Unit
) {
    var pitch by remember(speechPitch) { mutableFloatStateOf(speechPitch) }
    var rate by remember(speechRate) { mutableFloatStateOf(speechRate) }
    var phrase by remember { mutableStateOf("") }
    var response by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Background).padding(20.dp)) {
        Text("JARVIS", color = Primary, fontSize = 20.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold)
        DrawerButton("＋  New chat", onNewChat)
        Spacer(Modifier.height(22.dp))
        Text("CHAT HISTORY", color = Muted, fontSize = 11.sp, letterSpacing = 1.4.sp)
        val dateFormatter = remember { SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()) }
        threads.groupBy { dateFormatter.format(Date(it.updatedAt)) }.forEach { (date, datedThreads) ->
            Text(date, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
            datedThreads.forEach { thread ->
                Text(
                    thread.title,
                    color = Primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                        onThreadSelected(thread.id)
                    }.padding(vertical = 10.dp, horizontal = 8.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = Color(0xFF343537))
        Text("OFFLINE MODEL MANAGER", color = Muted, fontSize = 11.sp, letterSpacing = 1.2.sp, modifier = Modifier.padding(top = 16.dp))
        Text(
            modelStatus.name ?: modelStatus.message,
            color = Primary,
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 8.dp)
        )
        if (modelStatus.ready && modelStatus.message != "Local model ready") {
            Text(modelStatus.message, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }
        Text(
            if (modelStatus.ready) {
                val availableRam = modelStatus.availableRamBytes?.div(1024 * 1024)
                "${modelStatus.sizeBytes / (1024 * 1024)} MB model • ${availableRam ?: "?"} MB available RAM • 512-token context"
            }
            else "Models up to 1.5 GB • stored on device",
            color = Muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
        DrawerButton("Pick Local File (.task / .bin)", onPickModel)
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = Color(0xFF343537))
        Text("VOICE & TRIGGERS", color = Muted, fontSize = 11.sp, letterSpacing = 1.2.sp, modifier = Modifier.padding(top = 16.dp))
        Text("TTS pitch  ${"%.1f".format(pitch)}", color = Primary, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
        Slider(value = pitch, onValueChange = {
            pitch = it
            onConfigureVoice(rate, pitch, selectedVoice)
        }, valueRange = 0.7f..1.4f, colors = SliderDefaults.colors(thumbColor = Blue, activeTrackColor = Blue))
        Text("Speech rate  ${"%.1f".format(rate)}", color = Primary, fontSize = 13.sp)
        Slider(value = rate, onValueChange = {
            rate = it
            onConfigureVoice(rate, pitch, selectedVoice)
        }, valueRange = 0.7f..1.3f, colors = SliderDefaults.colors(thumbColor = Blue, activeTrackColor = Blue))
        VoicePicker(voiceNames, selectedVoice) { onConfigureVoice(rate, pitch, it) }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = phrase,
                onValueChange = { phrase = it },
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(Surface).padding(10.dp),
                textStyle = TextStyle(color = Primary, fontSize = 12.sp),
                decorationBox = { inner ->
                    Box {
                        if (phrase.isEmpty()) Text("Trigger phrase", color = Muted, fontSize = 12.sp)
                        inner()
                    }
                }
            )
            Spacer(Modifier.width(6.dp))
            BasicTextField(
                value = response,
                onValueChange = { response = it },
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(Surface).padding(10.dp),
                textStyle = TextStyle(color = Primary, fontSize = 12.sp),
                decorationBox = { inner ->
                    Box {
                        if (response.isEmpty()) Text("Local response", color = Muted, fontSize = 12.sp)
                        inner()
                    }
                }
            )
        }
        TextButton(
            onClick = {
                if (phrase.isNotBlank() && response.isNotBlank()) {
                    onSaveTrigger(phrase.trim(), response.trim())
                    phrase = ""
                    response = ""
                }
            },
            colors = ButtonDefaults.textButtonColors(contentColor = Blue)
        ) { Text("Add custom trigger") }
        LazyColumn {
            items(triggers, key = { it.phrase }) { trigger ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
                        Text(trigger.phrase, color = Primary, fontSize = 13.sp)
                        Text(trigger.response, color = Muted, fontSize = 11.sp, maxLines = 1)
                    }
                    Text("×", color = Muted, fontSize = 18.sp, modifier = Modifier.clickable {
                        onDeleteTrigger(trigger.phrase)
                    }.padding(8.dp))
                }
            }
        }
    }
}

@Composable
private fun DrawerButton(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Primary,
        fontSize = 13.sp,
        modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(22.dp)).background(Surface)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp)
    )
}

@Composable
private fun VoicePicker(names: List<String>, selectedVoice: String?, onSelect: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Text(
        "Voice: ${selectedVoice ?: "System default"}  ▾",
        color = Primary,
        fontSize = 13.sp,
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Surface)
            .clickable { expanded = true }.padding(horizontal = 12.dp, vertical = 9.dp)
    )
    if (expanded) {
        AlertDialog(
            onDismissRequest = { expanded = false },
            containerColor = Surface,
            title = { Text("On-device voice", color = Primary) },
            text = {
                LazyColumn {
                    item {
                        Text("System default", color = Primary, modifier = Modifier.fillMaxWidth().clickable {
                            onSelect(null)
                            expanded = false
                        }.padding(10.dp))
                    }
                    items(names) { voice ->
                        Text(voice, color = Primary, modifier = Modifier.fillMaxWidth().clickable {
                            onSelect(voice)
                            expanded = false
                        }.padding(10.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { expanded = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun LiveOverlay(
    status: VoiceStatus,
    selectedVoice: String?,
    onClose: () -> Unit,
    onMute: () -> Unit,
    voiceNames: List<String>,
    onVoiceSelected: (String?) -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val transition = rememberInfiniteTransition(label = "live-orb")
        val pulse by transition.animateFloat(
            initialValue = 0.92f,
            targetValue = if (status.phase == VoicePhase.LISTENING) 1.12f else 1.02f,
            animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "orb-pulse"
        )
        val rotation by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(if (status.phase == VoicePhase.THINKING) 2600 else 7000), RepeatMode.Restart),
            label = "orb-rotation"
        )
        Box(
            Modifier.fillMaxSize().background(Background).padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when (status.phase) {
                        VoicePhase.LISTENING -> "Listening"
                        VoicePhase.THINKING -> "Thinking"
                        VoicePhase.SPEAKING -> "Speaking"
                        VoicePhase.ERROR -> status.message ?: "Offline voice unavailable"
                        VoicePhase.IDLE -> "Live chat"
                    },
                    color = Muted,
                    fontSize = 14.sp,
                    letterSpacing = 1.2.sp
                )
                Spacer(Modifier.height(50.dp))
                Canvas(Modifier.size(250.dp).rotate(rotation)) {
                    val radius = size.minDimension * 0.33f * pulse
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x884285F4), Color(0x669B72CB), Color(0x00D96570)),
                            center = center,
                            radius = radius * 2.4f
                        ),
                        radius = radius * 2.4f
                    )
                    drawCircle(
                        brush = Brush.linearGradient(listOf(Blue, Violet, Pink)),
                        radius = radius,
                        center = center
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.48f),
                        radius = radius * 0.55f,
                        center = Offset(center.x - radius * 0.2f, center.y - radius * 0.22f)
                    )
                }
                Spacer(Modifier.height(42.dp))
                Text(
                    status.transcript.ifBlank { " " },
                    color = Primary,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    modifier = Modifier.height(58.dp),
                    maxLines = 2
                )
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 30.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Text(
                        "Mute",
                        color = Primary,
                        modifier = Modifier.clip(CircleShape).background(Surface).clickable(onClick = onMute)
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(Accent).clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) { Text("×", color = Color.White, fontSize = 32.sp) }
                    VoicePicker(voiceNames, selectedVoice, onVoiceSelected)
                }
            }
        }
    }
}

@Composable
private fun Sparkle(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val path = Path().apply {
            moveTo(size.width / 2f, 0f)
            cubicTo(size.width * .55f, size.height * .35f, size.width * .65f, size.height * .45f, size.width, size.height / 2f)
            cubicTo(size.width * .65f, size.height * .55f, size.width * .55f, size.height * .65f, size.width / 2f, size.height)
            cubicTo(size.width * .45f, size.height * .65f, size.width * .35f, size.height * .55f, 0f, size.height / 2f)
            cubicTo(size.width * .35f, size.height * .45f, size.width * .45f, size.height * .35f, size.width / 2f, 0f)
            close()
        }
        drawPath(path, brush = Accent)
        drawCircle(Color.White.copy(alpha = 0.3f), radius = size.minDimension * .09f, center = center)
    }
}

@Composable
private fun Waveform(modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier) {
        val heights = listOf(.35f, .65f, .95f, .55f, .8f)
        val gap = size.width / 8f
        heights.forEachIndexed { index, height ->
            val x = gap * (index + 1.5f)
            val lineHeight = size.height * height
            drawLine(
                color,
                start = Offset(x, (size.height - lineHeight) / 2),
                end = Offset(x, (size.height + lineHeight) / 2),
                strokeWidth = 2.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        }
    }
}
