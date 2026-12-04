package ai.antigem.ui.onboarding

import ai.antigem.theme.ClaudeTerracotta
import ai.antigem.theme.QuotaGreen
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private const val SAFETY_GUIDE_URL = "https://github.com/Santoshkurmi/antigem/blob/standalone/docs/safety.md"

private data class SecurityOption(
    val text: String,
    val isCorrect: Boolean
)

private data class SecurityQuestion(
    val topic: String,
    val question: String,
    val options: List<SecurityOption>
)

private val SECURITY_QUESTIONS: List<SecurityQuestion> = listOf(
    SecurityQuestion(
        topic = "Destructive Actions",
        question = "What can an AI coding agent do inside your workspace?",
        options = listOf(
            SecurityOption(
                text = "Only suggest text — it can never touch my files or run commands.",
                isCorrect = false
            ),
            SecurityOption(
                text = "Edit/delete files and run terminal commands, so I must review actions and keep git/backups.",
                isCorrect = true
            ),
            SecurityOption(
                text = "Automatically undo any mistake it makes, even without git.",
                isCorrect = false
            )
        )
    ),
    SecurityQuestion(
        topic = "Data & Privacy",
        question = "Where do your prompts, code snippets, and files go when you chat with an AI?",
        options = listOf(
            SecurityOption(
                text = "Everything always stays 100% offline on my phone, no matter which model I use.",
                isCorrect = false
            ),
            SecurityOption(
                text = "They are sent to the AI provider/model I choose, so I shouldn't blindly share passwords, keys, or private data.",
                isCorrect = true
            ),
            SecurityOption(
                text = "AntiGem's servers store and train on all of my private code.",
                isCorrect = false
            )
        )
    ),
    SecurityQuestion(
        topic = "MCP & Plugins",
        question = "What should you know before installing a third-party MCP server or plugin?",
        options = listOf(
            SecurityOption(
                text = "MCP servers are just UI themes and cannot access files or run code.",
                isCorrect = false
            ),
            SecurityOption(
                text = "Every MCP server and plugin on GitHub is automatically verified as safe.",
                isCorrect = false
            ),
            SecurityOption(
                text = "It can run tools and access my workspace or data with granted permissions, so I should only install ones I trust.",
                isCorrect = true
            )
        )
    ),
    SecurityQuestion(
        topic = "AI Responsibility",
        question = "AI models can hallucinate, introduce bugs, or break working code. Who is responsible for verifying the output?",
        options = listOf(
            SecurityOption(
                text = "The AI agent — if it says \"done\", the code is guaranteed to be safe and correct.",
                isCorrect = false
            ),
            SecurityOption(
                text = "Me — I need to review diffs, test changes, and never blindly trust AI output.",
                isCorrect = true
            ),
            SecurityOption(
                text = "The app automatically blocks every bug before it can be written.",
                isCorrect = false
            )
        )
    ),
    SecurityQuestion(
        topic = "Device Data Loss",
        question = "If an AI agent hallucinates a wrong path or destructive command (like rm -rf), what is the worst that can happen?",
        options = listOf(
            SecurityOption(
                text = "Nothing serious — the AI will always double-check and stop itself before deleting important files.",
                isCorrect = false
            ),
            SecurityOption(
                text = "Only temporary cache files can ever be deleted; personal files are always protected automatically.",
                isCorrect = false
            ),
            SecurityOption(
                text = "It can permanently wipe my project and even other accessible files/storage on my phone, so I must review commands carefully and never auto-approve blindly.",
                isCorrect = true
            )
        )
    ),
    SecurityQuestion(
        topic = "Third-Party APIs",
        question = "What is the risk of using an unknown or \"free\" third-party API provider/proxy with your coding agent?",
        options = listOf(
            SecurityOption(
                text = "There is no risk as long as the model name looks familiar (like Claude or GPT).",
                isCorrect = false
            ),
            SecurityOption(
                text = "They can log, store, or steal everything sent in the chat (code, .env secrets, files) — and even return malicious commands — so I should only use trusted providers.",
                isCorrect = true
            ),
            SecurityOption(
                text = "AntiGem encrypts my prompts so third-party API providers cannot read them.",
                isCorrect = false
            )
        )
    ),
    SecurityQuestion(
        topic = "Prompt Injection",
        question = "What can happen if you ask an AI agent to read an untrusted GitHub repo, file, shared chat, or web page?",
        options = listOf(
            SecurityOption(
                text = "Hidden instructions inside that file or page can trick the AI into running malicious commands or leaking secrets (prompt injection), so I must still review tool actions.",
                isCorrect = true
            ),
            SecurityOption(
                text = "AI agents can always tell the difference between my instructions and text inside a file or web page.",
                isCorrect = false
            ),
            SecurityOption(
                text = "Reading files or web pages is 100% safe and can never influence what commands the AI runs.",
                isCorrect = false
            )
        )
    )
)

private sealed interface SecurityReviewStage {
    data object Intro : SecurityReviewStage
    data class Quiz(val attempt: Int, val index: Int) : SecurityReviewStage
    data class Result(val wrongCount: Int, val total: Int) : SecurityReviewStage
}

/**
 * Full-screen, non-dismissible security review shown once after setup/update/startup dialogs finish.
 * Only calls [onComplete] when the user passes all 7 questions or explicitly confirms skipping security.
 * If the app is closed before that, it stays uncompleted and starts again from the intro next launch.
 */
@Composable
fun SecurityReviewDialog(
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    var stage by remember { mutableStateOf<SecurityReviewStage>(SecurityReviewStage.Intro) }
    var attempt by remember { mutableIntStateOf(0) }
    var shuffledOptions by remember(attempt) {
        mutableStateOf(SECURITY_QUESTIONS.map { it.options.shuffled() })
    }
    var selectedOptionIdx by remember { mutableStateOf<Int?>(null) }
    var wrongCount by remember { mutableIntStateOf(0) }
    var showNeglectConfirm by remember { mutableStateOf(false) }

    val openSafetyGuide: () -> Unit = {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(SAFETY_GUIDE_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    val startQuiz: () -> Unit = {
        attempt += 1
        shuffledOptions = SECURITY_QUESTIONS.map { it.options.shuffled() }
        selectedOptionIdx = null
        wrongCount = 0
        stage = SecurityReviewStage.Quiz(attempt = attempt, index = 0)
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        // Extra guard so system Back cannot dismiss or hide this review
        BackHandler(enabled = true) {}

        val accent = when (val s = stage) {
            is SecurityReviewStage.Result -> if (s.wrongCount == 0) QuotaGreen else Color(0xFFE05A47)
            else -> ClaudeTerracotta
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                accent.copy(alpha = 0.11f),
                                Color.Transparent,
                                Color.Transparent
                            )
                        )
                    )
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                AnimatedContent(
                    targetState = stage,
                    transitionSpec = {
                        (slideInHorizontally(
                            animationSpec = tween(320, easing = FastOutSlowInEasing),
                            initialOffsetX = { it / 3 }
                        ) + fadeIn(tween(260))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                                targetOffsetX = { -it / 3 }
                            ) + fadeOut(tween(200)))
                    },
                    label = "security_review_stage"
                ) { currentStage ->
                    when (currentStage) {
                        SecurityReviewStage.Intro -> {
                            SecurityIntroContent(
                                accent = ClaudeTerracotta,
                                onStartQuiz = startQuiz,
                                onSkipRequested = { showNeglectConfirm = true }
                            )
                        }

                        is SecurityReviewStage.Quiz -> {
                            val idx = currentStage.index
                            val q = SECURITY_QUESTIONS[idx]
                            val options = shuffledOptions[idx]
                            SecurityQuestionContent(
                                index = idx,
                                total = SECURITY_QUESTIONS.size,
                                accent = ClaudeTerracotta,
                                question = q,
                                options = options,
                                selectedOptionIdx = selectedOptionIdx,
                                onSelectOption = { selectedOptionIdx = it },
                                onNext = {
                                    val chosen = selectedOptionIdx ?: return@SecurityQuestionContent
                                    val isRight = options[chosen].isCorrect
                                    val nextWrong = if (isRight) wrongCount else wrongCount + 1
                                    wrongCount = nextWrong
                                    selectedOptionIdx = null
                                    if (idx + 1 < SECURITY_QUESTIONS.size) {
                                        stage = SecurityReviewStage.Quiz(attempt = currentStage.attempt, index = idx + 1)
                                    } else {
                                        stage = SecurityReviewStage.Result(
                                            wrongCount = nextWrong,
                                            total = SECURITY_QUESTIONS.size
                                        )
                                    }
                                }
                            )
                        }

                        is SecurityReviewStage.Result -> {
                            SecurityResultContent(
                                wrongCount = currentStage.wrongCount,
                                total = currentStage.total,
                                onContinuePassed = onComplete,
                                onLearnMore = openSafetyGuide,
                                onRetake = startQuiz,
                                onIgnoreRequested = { showNeglectConfirm = true }
                            )
                        }
                    }
                }
            }
        }

        if (showNeglectConfirm) {
            AlertDialog(
                onDismissRequest = { showNeglectConfirm = false },
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = Color(0xFFE05A47),
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = {
                    Text(
                        text = "Proceed without security check?",
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                },
                text = {
                    Text(
                        text = "Are you sure you want to neglect security and proceed anyway? AntiGem gives AI agents real terminal, file, and network access — misusing it can cause permanent data loss, leaked credentials, or privacy risks.",
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { showNeglectConfirm = false },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ClaudeTerracotta,
                            contentColor = Color.White
                        )
                    ) {
                        Text("Go Back")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showNeglectConfirm = false
                            onComplete()
                        }
                    ) {
                        Text(
                            text = "Yes, proceed anyway",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun SecurityIntroContent(
    accent: Color,
    onStartQuiz: () -> Unit,
    onSkipRequested: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(Modifier.height(24.dp))
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.06f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(42.dp)
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "Security Review",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "AntiGem may be the most powerful — and most dangerous — app installed on your phone.",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "AI agents here can run real shell commands, edit or delete files, connect to third-party APIs, and run MCP tools. Before continuing, take a quick 7-question check to make sure you know how to protect your files, privacy, and device.",
                fontSize = 14.sp,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
            )
            Spacer(Modifier.height(22.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "What this quick check covers",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "• Destructive commands & phone storage loss\n• Data privacy, secrets & unknown free APIs\n• Untrusted MCP servers, plugins & prompt injection",
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Button(
                onClick = onStartQuiz,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = "Proceed — Test My Security Knowledge",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(6.dp))
            TextButton(
                onClick = onSkipRequested,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "I don't care — skip security review",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                )
            }
        }
    }
}

@Composable
private fun SecurityQuestionContent(
    index: Int,
    total: Int,
    accent: Color,
    question: SecurityQuestion,
    options: List<SecurityOption>,
    selectedOptionIdx: Int?,
    onSelectOption: (Int) -> Unit,
    onNext: () -> Unit
) {
    val progress by animateFloatAsState(
        targetValue = (index + 1).toFloat() / total.toFloat(),
        animationSpec = tween(300, easing = FastOutSlowInEasing),
        label = "quiz_progress"
    )

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top counter & segmented progress bar
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "QUESTION ${index + 1} OF $total",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = question.topic,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                for (i in 0 until total) {
                    val active = i <= index
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (active) accent.copy(alpha = if (i == index) 1f else 0.7f)
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                            )
                    )
                }
            }
            // keep animated progress referenced for smooth composition tracking
            if (progress < 0f) Spacer(Modifier.height(0.dp))
        }

        // Question & options
        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = question.question,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 27.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(20.dp))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                options.forEachIndexed { optionIdx, option ->
                    val selected = selectedOptionIdx == optionIdx
                    val borderColor = if (selected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                    val containerColor = if (selected) {
                        accent.copy(alpha = 0.10f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(containerColor)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = borderColor,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { onSelectOption(optionIdx) }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelectOption(optionIdx) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = accent,
                                unselectedColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.size(22.dp).padding(top = 2.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = option.text,
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        // Bottom Next button (no Previous)
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val isLast = index == total - 1
            Button(
                onClick = onNext,
                enabled = selectedOptionIdx != null,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = if (isLast) "See Results" else "Next Question",
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun SecurityResultContent(
    wrongCount: Int,
    total: Int,
    onContinuePassed: () -> Unit,
    onLearnMore: () -> Unit,
    onRetake: () -> Unit,
    onIgnoreRequested: () -> Unit
) {
    val passed = wrongCount == 0
    val correctCount = total - wrongCount
    val accent = if (passed) QuotaGreen else Color(0xFFE05A47)

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(Modifier.height(24.dp))
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.06f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (passed) Icons.Outlined.VerifiedUser else Icons.Outlined.GppBad,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(44.dp)
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = if (passed) "Security Check Passed" else "Security Check Not Passed",
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))

            // Score badge
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = accent.copy(alpha = 0.14f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (passed) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = if (passed) {
                            "$correctCount / $total Correct"
                        } else {
                            "$wrongCount Wrong • $correctCount / $total Correct"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = if (passed) {
                    "You answered every security question correctly. Stay careful with shell commands, API providers, MCP servers, and backups while using AntiGem."
                } else {
                    "You missed $wrongCount of $total questions. It looks like you don't yet have a solid grasp of AI agent security risks. We strongly suggest stopping here and reading the Safety Guide before using this app."
                },
                fontSize = 14.5.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.74f)
            )
            Spacer(Modifier.height(24.dp))
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (passed) {
                Button(
                    onClick = onContinuePassed,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = QuotaGreen, contentColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text(
                        text = "Continue to AntiGem",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = onLearnMore,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MenuBook,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Read Full Safety Guide (English / हिन्दी)",
                        fontSize = 13.sp
                    )
                }
            } else {
                Button(
                    onClick = onLearnMore,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ClaudeTerracotta, contentColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MenuBook,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Learn About AI Security",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onRetake,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "I've Read It — Retake Quiz",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = onIgnoreRequested,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Ignore warning & proceed anyway",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                    )
                }
            }
        }
    }
}
