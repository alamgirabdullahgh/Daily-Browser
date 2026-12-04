package ai.antigem.ui.attention

import ai.antigem.data.attention.AgentNotifier
import ai.antigem.data.attention.AttentionHub
import ai.antigem.i18n.L
import ai.antigem.ui.components.AppToastHelper
import ai.antigem.ui.components.ChatToastType
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * The in-app banner of [AgentNotifier]: another chat needs you (Approve / Deny or the question's options right here)
 * or has finished. Nothing is drawn while there is no banner.
 */
@Composable
fun AttentionBanner() {
    val banner by AgentNotifier.banner.collectAsState()
    // the last banner stays drawn while it slides away (a plain holder: [banner] already recomposes this)
    val last = remember { arrayOfNulls<AgentNotifier.Banner>(1) }
    banner?.let { last[0] = it }
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            visible = banner != null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut()
        ) {
            last[0]?.let { BannerCard(it) }
        }
    }
}

@Composable
private fun BannerCard(b: AgentNotifier.Banner) {
    val scope = rememberCoroutineScope()
    val open = {
        AgentNotifier.dismissBanner()
        AttentionHub.openInApp(b.chatId, b.agent)
    }
    fun act(action: String, answer: String? = null) {
        val item = b.item ?: return
        scope.launch {
            AttentionHub.answer(b.chatId, item.id, action, answer)
                .onFailure { AppToastHelper.showToast(L.attention.notifier.didNotWorkValue(it.message.orEmpty()), ChatToastType.ERROR) }
        }
    }
    val dot = when (b.kind) {
        AgentNotifier.BannerKind.NEEDS -> Color(0xFFF5A524)
        AgentNotifier.BannerKind.DONE -> Color(0xFF3CB371)
        AgentNotifier.BannerKind.FAILED -> MaterialTheme.colorScheme.error
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = open)
    ) {
        Column(Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(b.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        b.text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { AgentNotifier.dismissBanner() }) {
                    Icon(Icons.Default.Close, contentDescription = L.attention.banner.dismiss, modifier = Modifier.size(18.dp))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                val item = b.item
                if (b.canAnswer && item != null) {
                    if (AttentionHub.isYesNo(item)) {
                        TextButton(onClick = { act("deny") }) { Text(if (item.kind == AttentionHub.PLAN) L.attention.agentNotifier.keepPlanning else L.attention.notifier.deny) }
                        FilledTonalButton(onClick = { act("approve") }) { Text(L.attention.notifier.approve) }
                    } else {
                        item.options.take(3).forEach { o ->
                            TextButton(onClick = { act("answer", o) }) { Text(o, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
                TextButton(onClick = open) { Text(L.attention.notifier.open) }
            }
        }
    }
}
