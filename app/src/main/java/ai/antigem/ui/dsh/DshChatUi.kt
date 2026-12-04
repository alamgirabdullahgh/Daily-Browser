package ai.antigem.ui.dsh

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.antigem.data.agent.dsh.DshChatBackend
import ai.antigem.data.agent.dsh.DshPending
import ai.antigem.data.agent.dsh.DshPreferences
import ai.antigem.data.agent.dsh.DshState
import ai.antigem.data.agent.dsh.DshTranscript
import ai.antigem.data.agent.opencode.str
import ai.antigem.domain.model.AgentKind
import ai.antigem.domain.model.AiModel
import ai.antigem.domain.model.ChatMessage
import ai.antigem.ui.agents.AgentSheetHeader
import ai.antigem.ui.agents.ApprovalChoice
import ai.antigem.ui.agents.ApprovalItem
import ai.antigem.ui.claude.ControlChip
import ai.antigem.ui.components.DshAccent
import kotlinx.coroutines.launch
import ai.antigem.i18n.L

/**
 * dsh's approval requests as approval-panel items: allow once, or deny with an optional note dsh gets right away.
 * (Rare on Android: dsh runs with full access there, see Settings → DeepSeek Harness → Permissions.)
 */
fun dshApprovalItems(pending: List<DshPending>, backend: DshChatBackend, messages: List<ChatMessage>): List<ApprovalItem> =
    pending.map { p ->
        // dsh's plan review: the plan as markdown, approve or keep planning (with a note for the model)
        p.planReview?.let { review ->
            return@map ApprovalItem(
                key = p.key,
                agent = AgentKind.DSH,
                icon = Icons.Outlined.Lightbulb,
                title = L.agent.dshTranscript.reviewThePlan,
                subtitle = review.str("question"),
                markdown = review.str("detail"),
                primary = ApprovalChoice(L.attention.notifier.approve) { backend.approve(p.key) },
                denyLabel = L.attention.agentNotifier.keepPlanning,
                denyPlaceholder = L.dsh.chatUi.whatShouldChangeInThePlan,
                onDeny = { backend.deny(p.key, it) }
            )
        }
        val tool = p.callId?.let { DshTranscript.safeId(it) }?.let { id ->
            messages.asReversed().firstNotNullOfOrNull { m -> m.toolCalls.firstOrNull { it.id == id } }
        }
        val name = p.toolName.ifBlank { tool?.name.orEmpty() }
        ApprovalItem(
            key = p.key,
            agent = AgentKind.DSH,
            icon = if (name == "bash") Icons.Outlined.Terminal else Icons.Outlined.Shield,
            title = if (name.isBlank()) L.dsh.chatUi.allowThis else "Allow ${name}?",
            subtitle = tool?.filePath,
            preview = tool?.command?.takeIf { it.isNotBlank() }?.let { if (name == "bash") "$ $it" else it },
            reason = p.reason,
            primary = ApprovalChoice(L.dsh.chatUi.allowOnce) { backend.approve(p.key) },
            denyPlaceholder = L.dsh.chatUi.tellDeepseekHarnessWhatToDo,
            onDeny = { backend.deny(p.key, it) }
        )
    }

/** A reasoning effort as the chips and sheets name it. */
fun dshEffortLabel(effort: String): String = when (effort) {
    "" -> L.dsh.chatUi.default
    "off" -> L.common.off
    "xhigh" -> L.dsh.chatUi.extraHigh
    else -> effort.replaceFirstChar { it.uppercase() }
}

/** "42K / 1M" */
private fun tokens(n: Long) = DshChatBackend.tokenLabel(n)

/**
 * dsh chat controls above the input: plan mode, reasoning effort, the context meter, the to-do list, browser access
 * and the prompt list.
 */
@Composable
fun DshControlsStrip(backend: DshChatBackend) {
    val efforts by backend.efforts.collectAsState()
    val effort by backend.effort.collectAsState()
    val plan by backend.planMode.collectAsState()
    val todos by backend.todos.collectAsState()
    val context by backend.contextUse.collectAsState()
    val restartPending by backend.settings.restartPending.collectAsState()
    var effortSheet by remember { mutableStateOf(false) }
    var contextSheet by remember { mutableStateOf(false) }
    var todoSheet by remember { mutableStateOf(false) }
    var browserDialog by remember { mutableStateOf(false) }
    // 4dp like the other agents' rows: the input area keeps its height when switching agents
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
        if (restartPending) {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Info, null, tint = DshAccent, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(6.dp))
                Text(L.dsh.chatUi.newSettingsApplyWhenDeepseekHarness, fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            ControlChip(
                text = if (plan) L.dsh.chatUi.planMode else L.dsh.chatUi.plan,
                icon = Icons.Outlined.Lightbulb,
                color = ai.antigem.theme.AppColors.accentTeal,
                highlighted = plan,
                onClick = { backend.setPlanMode(!plan) }
            )
            if (efforts.isNotEmpty()) ControlChip(
                text = L.dsh.chatUi.reasoningDsheffortlabel(dshEffortLabel(effort)),
                icon = Icons.Outlined.Psychology,
                color = DshAccent,
                highlighted = effort == "high" || effort == "xhigh" || effort == "max",
                onClick = { effortSheet = true }
            )
            val (used, window) = context
            if (used > 0) {
                val share = if (window > 0) (used * 100 / window).toInt() else -1
                ControlChip(
                    text = if (share >= 0) "Context ${share}%" else L.dsh.chatUi.contextTokens(tokens(used)),
                    icon = Icons.Outlined.DataUsage,
                    color = if (share >= 80) ai.antigem.theme.AppColors.warning else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                    highlighted = share >= 80,
                    onClick = { contextSheet = true }
                )
            }
            if (todos.isNotEmpty()) {
                val done = todos.count { it.second == "completed" }
                ControlChip(
                    text = L.dsh.chatUi.toDosDoneTodoscount(done, todos.size),
                    icon = Icons.Outlined.Checklist,
                    color = if (done == todos.size) ai.antigem.theme.AppColors.success else DshAccent,
                    onClick = { todoSheet = true }
                )
            }
            ControlChip(
                text = L.dsh.chatUi.browser,
                icon = Icons.Outlined.Language,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                onClick = { browserDialog = true }
            )
            ai.antigem.ui.chat.PromptsChip()
        }
    }
    if (effortSheet) {
        ai.antigem.ui.claude.ClaudePickerSheet(L.dsh.chatUi.reasoning, L.dsh.chatUi.howLongTheModelThinksBefore, { effortSheet = false }, agent = AgentKind.DSH) {
            (listOf("") + efforts).forEach { e ->
                ai.antigem.ui.claude.PickerOption(
                    title = dshEffortLabel(e),
                    description = when (e) {
                        "" -> L.dsh.chatUi.theModelsOwnDefault
                        "off", "minimal", "low" -> L.dsh.chatUi.fastAnswersForSimpleTasks
                        "medium" -> L.dsh.chatUi.balancedTheUsualChoice
                        "high" -> L.dsh.chatUi.thinksLongerOnHardProblemsMore
                        else -> L.dsh.chatUi.longestThinkingUsesTheMostTokens
                    },
                    color = DshAccent,
                    selected = e == effort,
                    icon = Icons.Outlined.Psychology,
                    onClick = { backend.selectEffort(e); effortSheet = false }
                )
            }
            SheetNote(L.dsh.chatUi.appliesToTheChatsNextMessage)
        }
    }
    if (contextSheet) {
        val (used, window) = context
        ai.antigem.ui.claude.ClaudePickerSheet(L.dsh.chatUi.context, L.dsh.chatUi.howMuchOfTheModelsContext, { contextSheet = false }, agent = AgentKind.DSH) {
            Text(
                if (window > 0) L.dsh.chatUi.tokensOfTokens2TokensValue(tokens(used), tokens(window), used * 100 / window) else L.dsh.chatUi.tokensTokens(tokens(used)),
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(4.dp)
            )
            SheetNote(L.dsh.chatUi.compactingReplacesTheChatSoFar)
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { backend.compact(); contextSheet = false },
                colors = ButtonDefaults.buttonColors(containerColor = DshAccent, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp)
            ) { Text(L.dsh.chatUi.compactTheChat) }
        }
    }
    if (todoSheet) {
        ai.antigem.ui.claude.ClaudePickerSheet(L.dsh.chatUi.toDos, L.dsh.chatUi.theListTheAgentKeepsWhile, { todoSheet = false }, agent = AgentKind.DSH) {
            todos.forEach { (text, status) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 4.dp), verticalAlignment = Alignment.Top) {
                    Text(when (status) { "completed" -> "☑"; "in_progress" -> "◐"; else -> "☐" }, fontSize = 15.sp, color = DshAccent)
                    Spacer(Modifier.width(8.dp))
                    Text(text, fontSize = 13.5.sp, lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (status == "completed") 0.55f else 0.9f))
                }
            }
        }
    }
    if (browserDialog) {
        DshBrowserDialog(backend, backend.currentConversation.value?.id) { browserDialog = false }
    }
}

@Composable
private fun SheetNote(text: String) {
    Row(Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f), modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 11.5.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
    }
}

/**
 * Browser access: dsh's own web UI (the same chats, the same process), opened on this chat through dsh's login link.
 * Off → offer to turn it on; just turned on while a reply runs → offer the restart (it stops the reply).
 */
@Composable
fun DshBrowserDialog(backend: DshChatBackend, sessionId: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var link by remember { mutableStateOf<ai.antigem.data.agent.dsh.DshWebLink?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    // a chat that exists only in the app yet has nothing to open
    val chat = sessionId?.takeIf { id -> backend.conversations.value.any { it.id == id } }
    suspend fun load() {
        loading = true
        error = null
        backend.client.webLink(chat)
            .onSuccess { link = it; if (!it.success && it.web_enabled && !it.restart_required) error = it.error }
            .onFailure { error = it.message }
        loading = false
    }
    LaunchedEffect(Unit) { load() }
    val remote = ai.antigem.data.preferences.AuthPreferences.currentRemoteMode
    val l = link
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Language, null, tint = DshAccent) },
        title = { Text(L.dsh.chatUi.openInABrowser, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = DshAccent)
                        Spacer(Modifier.width(8.dp))
                        Text(L.dsh.chatUi.askingDeepseekHarnessForTheLink, fontSize = 13.sp)
                    }
                    l != null && !l.web_enabled -> Text(
                        L.dsh.chatUi.browserAccessIsOffTurnedOn,
                        fontSize = 13.sp, lineHeight = 18.sp
                    )
                    l != null && l.restart_required -> Text(
                        L.dsh.chatUi.deepseekHarnessHasToRestartTo,
                        fontSize = 13.sp, lineHeight = 18.sp
                    )
                    l != null && l.success -> {
                        Text(if (chat != null) L.dsh.chatUi.dshsWebPageOpensOnThis else
                            L.dsh.chatUi.dshsWebPageOpensOnIts, fontSize = 13.sp, lineHeight = 18.sp)
                        if (remote) Text(L.dsh.chatUi.theServerRunsOnAnotherMachine, fontSize = 12.sp,
                            color = ai.antigem.theme.AppColors.warning)
                    }
                }
                error?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            when {
                l != null && !l.web_enabled -> Button(
                    onClick = {
                        busy = true
                        backend.settings.setWeb(true) { err ->
                            busy = false
                            if (err != null) error = err else scope.launch { load() }
                        }
                    },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = DshAccent, contentColor = Color.White)
                ) { Text(L.dsh.chatUi.turnOn) }
                l != null && l.restart_required -> Button(
                    onClick = {
                        busy = true
                        backend.restartServer { err ->
                            busy = false
                            if (err != null) error = err else scope.launch { load() }
                        }
                    },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = DshAccent, contentColor = Color.White)
                ) { Text(L.dsh.chatUi.restartNow) }
                l != null && l.success && l.url.isNotBlank() -> Column(horizontalAlignment = Alignment.End) {
                    Button(
                        onClick = {
                            ai.antigem.ui.browser.BrowserSessionManager.instance.openUrl(l.url, newTab = true)
                            ai.antigem.ui.chat.ChatViewModelHolder.peek()?.requestViewMode("BROWSER")
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DshAccent, contentColor = Color.White)
                    ) {
                        Icon(Icons.Outlined.OpenInBrowser, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(L.dsh.chatUi.inTheAppsBrowser)
                    }
                    TextButton(onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(l.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        onDismiss()
                    }) { Text(L.dsh.chatUi.inYourBrowser) }
                    TextButton(onClick = {
                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                            ?.setPrimaryClip(ClipData.newPlainText("DeepSeek Harness", l.url))
                        ai.antigem.ui.components.AppToastHelper.showToast(L.dsh.chatUi.linkCopied, ai.antigem.ui.components.ChatToastType.SUCCESS)
                        onDismiss()
                    }) {
                        Icon(Icons.Outlined.ContentCopy, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(L.dsh.chatUi.copyTheLink)
                    }
                }
                else -> TextButton(onClick = { scope.launch { load() } }, enabled = !loading) { Text(L.dsh.chatUi.tryAgain) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.dsh.chatUi.close) } }
    )
}

/** dsh's model picker: every model of every provider it has a key for, by provider. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DshModelSheet(backend: DshChatBackend, onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    val models by backend.availableModels.collectAsState()
    val selected by backend.selectedModelId.collectAsState()
    val refreshing by backend.isRefreshingModels.collectAsState()
    val error by backend.modelsError.collectAsState()
    val live by backend.models.collectAsState()
    var query by remember { mutableStateOf("") }
    // the provider chip last picked ("" = All); a provider that is gone shows All
    var filter by remember { mutableStateOf(backend.prefs.pickerProvider()) }
    // the list comes from the running dsh: read it (starting dsh) when the picker opens without it
    LaunchedEffect(Unit) { if (live.isEmpty()) backend.refreshModels() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 16.dp).navigationBarsPadding()) {
            AgentSheetHeader(
                AgentKind.DSH,
                title = L.dsh.chatUi.selectModel,
                detail = if (models.isNotEmpty()) "${models.size} models" else null,
                refreshing = refreshing,
                onRefresh = { backend.refreshModels() }
            )
            val byProvider = remember(models) { models.groupBy { DshPreferences.providerOf(it.id) } }
            val chips = if (byProvider.size < 2) emptyList() else {
                listOf(ai.antigem.ui.models.ProviderChip("", L.models.providerFilter.all, models.size)) +
                    byProvider.map { (id, list) -> ai.antigem.ui.models.ProviderChip(id, list.first().baseName.ifBlank { id }, list.size, list.any { it.id == selected }) }
            }
            val shownProvider = filter.takeIf { f -> chips.any { it.key == f } }.orEmpty()
            val shown = remember(models, query, shownProvider) {
                byProvider.filterKeys { shownProvider.isEmpty() || it == shownProvider }
                    .mapValues { (_, list) ->
                        list.filter { m -> query.isBlank() || m.displayName.contains(query, true) || m.id.contains(query, true) || m.description.contains(query, true) }
                    }.filterValues { it.isNotEmpty() }
            }
            Spacer(Modifier.height(10.dp))
            if (models.size > 8) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    leadingIcon = { Icon(Icons.Outlined.Search, null) }, placeholder = { Text(L.dsh.chatUi.searchModels) },
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
            }
            if (chips.isNotEmpty()) {
                ai.antigem.ui.models.ProviderFilterRow(chips, shownProvider, DshAccent) {
                    filter = it
                    backend.prefs.setPickerProvider(it)
                }
                Spacer(Modifier.height(8.dp))
            }
            if (live.isEmpty() && refreshing) Text(L.dsh.chatUi.startingDeepseekHarnessToListIts, fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 4.dp))
            error?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 6.dp)) }
            if (models.isEmpty() && !refreshing) Text(
                L.dsh.chatUi.noModelsYetAddAProviders,
                fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp)
            )
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
                shown.forEach { (provider, list) ->
                    if (shown.size > 1 || chips.isEmpty()) item(key = "provider:$provider") {
                        Text(
                            "${list.first().baseName.ifBlank { provider }} · ${list.size}",
                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = DshAccent,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp, start = 4.dp)
                        )
                    }
                    items(list, key = { it.id }) { m -> DshModelRow(m, m.id == selected) { backend.selectModel(m.id); onDismiss() } }
                }
            }
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = { onDismiss(); onOpenSettings() }) {
                Icon(Icons.Outlined.Settings, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(L.dsh.chatUi.providersAndKeys)
            }
        }
    }
}

@Composable
private fun DshModelRow(m: AiModel, isOn: Boolean, onPick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isOn) DshAccent.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isOn) DshAccent.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).selectable(selected = isOn, role = Role.RadioButton, onClick = onPick)
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(m.displayName, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(DshPreferences.modelOf(m.id).takeIf { it != m.displayName }, m.description.ifBlank { null }).filterNotNull().joinToString(" · "),
                    fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f), maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            if (m.supportsImages == true) Icon(Icons.Outlined.Image, L.dsh.chatUi.readsImages, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f), modifier = Modifier.size(16.dp))
            if (m.supportsThinking) {
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Outlined.Psychology, L.dsh.chatUi.reasoning, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f), modifier = Modifier.size(16.dp))
            }
            if (isOn) {
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Outlined.Check, null, tint = DshAccent, modifier = Modifier.size(20.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// ChatScreen's content lambdas already hold as many values as the JVM allows (255): one more captured local there
// breaks the app at runtime. So ChatScreen reaches DeepSeek Harness through these, which read the app's one
// ChatViewModel (or app-wide state) and capture nothing.

/** What ChatScreen asks of the settings dialog for dsh (the page to open on). */
object DshScreen {
    /** The DeepSeek Harness page Settings opens on next (null: its page list). */
    var settingsPage by mutableStateOf<DshSettingsPage?>(null)
}

/** Opens Settings → DeepSeek Harness ([page]: one of its pages). */
fun openDshSettings(page: DshSettingsPage? = null) {
    DshScreen.settingsPage = page
    ai.antigem.ui.chat.ChatViewModelHolder.peek()?.requestSettingsSection(
        (if (page != null) ai.antigem.ui.settings.SettingsSection.DSH_PAGE else ai.antigem.ui.settings.SettingsSection.DSH).name
    )
}

/** The chat on screen is a DeepSeek Harness chat. */
@Composable
fun isDshChatOnScreen(): Boolean =
    ai.antigem.ui.chat.ChatViewModelHolder.peek()?.activeAgent?.collectAsState()?.value == AgentKind.DSH

/** The same, outside composition (a click or send handler). */
fun dshChatOnScreenNow(): Boolean =
    ai.antigem.ui.chat.ChatViewModelHolder.peek()?.currentConversation?.value?.agent == AgentKind.DSH

/** Where DeepSeek Harness stands (installed, server), for the chat screen. */
@Composable
fun dshStateOnScreen(): DshState =
    ai.antigem.ui.chat.ChatViewModelHolder.peek()?.dshBackend?.state?.collectAsState()?.value ?: DshState.CHECKING

/** The dsh chat's controls strip, for the chat screen. */
@Composable
fun DshControlsStripOnScreen() {
    ai.antigem.ui.chat.ChatViewModelHolder.peek()?.dshBackend?.let { DshControlsStrip(it) }
}

/** dsh's model picker, for the chat screen. */
@Composable
fun DshModelSheetOnScreen(onDismiss: () -> Unit) {
    val b = ai.antigem.ui.chat.ChatViewModelHolder.peek()?.dshBackend ?: return
    DshModelSheet(b, onOpenSettings = { openDshSettings(DshSettingsPage.PROVIDERS) }, onDismiss = onDismiss)
}

/**
 * A dsh "/" command of the app ("/model", "/settings", "/mcp", "/new") typed or picked in a dsh chat: done here.
 * [openModelPicker] shows the model sheet. False when [text] is not one (or the chat on screen is not dsh's).
 */
fun runDshAppCommand(text: String, openModelPicker: () -> Unit): Boolean {
    if (!dshChatOnScreenNow()) return false
    val vm = ai.antigem.ui.chat.ChatViewModelHolder.peek() ?: return false
    val cmd = vm.dshBackend.appCommand(text) ?: return false
    when (cmd) {
        DshChatBackend.AppCommand.MODEL_PICKER -> openModelPicker()
        DshChatBackend.AppCommand.SETTINGS -> openDshSettings()
        DshChatBackend.AppCommand.MCP -> openDshSettings(DshSettingsPage.MCP)
        DshChatBackend.AppCommand.NEW_CHAT -> vm.startNewChat(AgentKind.DSH)
    }
    return true
}

/**
 * A long dsh chat opens on its newest turns: at the top of the list (scrolled up to the oldest loaded message) this
 * reads the turns before them. The list keeps its place on the message that was on top.
 */
@Composable
fun DshEarlierTurnsChip(listState: androidx.compose.foundation.lazy.LazyListState, modifier: Modifier = Modifier) {
    if (!isDshChatOnScreen()) return
    val b = ai.antigem.ui.chat.ChatViewModelHolder.peek()?.dshBackend ?: return
    val older by b.hasOlder.collectAsState()
    if (!older) return
    val atTop by remember(listState) { androidx.compose.runtime.derivedStateOf { !listState.canScrollBackward } }
    if (!atTop) return
    val loading by b.isLoadingOlder.collectAsState()
    Surface(
        onClick = { b.loadOlderHistory() },
        enabled = !loading,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, DshAccent.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 1.5.dp, color = DshAccent)
                Spacer(Modifier.width(8.dp))
            }
            Text(L.dsh.chatUi.showEarlierMessages, fontSize = 12.5.sp, color = DshAccent, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** The setup card a fresh dsh chat shows while dsh can't be used (not installed, server off…). */
@Composable
fun DshSetupPromptOnScreen(entry: ai.antigem.ui.agents.AgentStatusEntry?, onServerLogs: () -> Unit) {
    val state = dshStateOnScreen()
    ai.antigem.ui.agents.AgentSetupPrompt(
        agent = AgentKind.DSH,
        title = when (state) {
            DshState.CHECKING -> L.dsh.chatUi.startingDeepseekHarness
            DshState.NOT_INSTALLED -> L.dsh.chatUi.deepseekHarnessIsNotInstalled
            else -> L.dsh.chatUi.deepseekHarnessIsUnavailable
        },
        message = if (state == DshState.CHECKING) L.dsh.chatUi.waitingForTheServerToCome else entry?.detail ?: state.label,
        statusColor = entry?.color,
        actionLabel = entry?.action?.label,
        onAction = { entry?.action?.onClick?.invoke() },
        secondaryLabel = if (state == DshState.CHECKING) null else L.dsh.chatUi.serverLogs,
        onSecondary = onServerLogs
    )
}

/** Settings rows that open a dsh page from the chat (install, providers). */
@Composable
fun DshProvidersHint() {
    OutlinedButton(onClick = { openDshSettings(DshSettingsPage.PROVIDERS) }, shape = RoundedCornerShape(12.dp)) { Text(L.dsh.chatUi.providersAndKeys) }
}
