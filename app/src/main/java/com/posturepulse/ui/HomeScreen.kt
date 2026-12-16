package com.posturepulse.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.posturepulse.checks.Finding
import com.posturepulse.checks.Report
import com.posturepulse.checks.Scoring
import com.posturepulse.checks.Status

private enum class Tab(val title: String, val statuses: Set<Status>) {
    ATTENTION("Needs attention", setOf(Status.FAIL, Status.WARN)),
    MANUAL("Check yourself", setOf(Status.MANUAL, Status.UNKNOWN)),
    GOOD("All good", setOf(Status.PASS, Status.INFO)),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: AuditViewModel = viewModel()) {
    val report by vm.report.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.ATTENTION) }

    // Re-scan every time the user comes back (e.g. after fixing something in Settings).
    LifecycleResumeEffect(Unit) {
        vm.scan()
        onPauseOrDispose { }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Posture Pulse") },
                actions = {
                    IconButton(onClick = vm::scan, enabled = !scanning) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Scan again")
                    }
                },
            )
        },
    ) { padding ->
        val r = report
        if (r == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        val shown = r.findings.filter { it.status in tab.statuses }
            .sortedWith(compareBy<Finding>({ it.status.ordinal }, { it.severity.ordinal }))
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { ScoreHeader(r, scanning) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tab.entries.forEach { t ->
                        val n = r.findings.count { it.status in t.statuses }
                        FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text("${t.title} ($n)") })
                    }
                }
            }
            if (shown.isEmpty()) {
                item {
                    Text(
                        if (tab == Tab.ATTENTION) "Nothing needs attention. Nice work." else "Nothing here.",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
            items(shown, key = { it.id }) { FindingCard(it, Scoring.pointsLost(it, r.findings)) }
            item { PrivacyFooter() }
        }
    }
}

@Composable
private fun ScoreHeader(r: Report, scanning: Boolean) {
    val dark = isSystemInDarkTheme()
    val color = scoreColor(r.score, dark)
    val track = MaterialTheme.colorScheme.surfaceVariant
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(112.dp)) {
                    val stroke = 12.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(track, -90f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    drawArc(
                        color, -90f, 360f * r.score / 100f, false, Offset(inset, inset), arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
                Text("${r.score}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(20.dp))
            Column {
                Text(r.grade, style = MaterialTheme.typography.headlineSmall, color = color, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                if (Scoring.hasCriticalFail(r.findings)) {
                    Text(
                        "A critical issue keeps this below 60 until it's fixed",
                        style = MaterialTheme.typography.bodySmall,
                        color = color,
                    )
                }
                val bad = r.findings.count { it.status == Status.FAIL || it.status == Status.WARN }
                Text("$bad of ${r.scoredCount} scored checks need attention", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${r.manualCount} things Android won't let apps read: check those yourself",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (scanning) {
                    Spacer(Modifier.height(4.dp))
                    Text("Scanning…", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun FindingCard(f: Finding, pointsLost: Int) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    var expanded by rememberSaveable(f.id) { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize().clickable { expanded = !expanded },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(f.status.icon(), contentDescription = f.status.label(), tint = f.status.color(dark))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(f.title, style = MaterialTheme.typography.titleMedium)
                    Text(f.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
            }
            if (expanded) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "${f.status.label()} · ${f.category.title} · ${f.severity.name.lowercase().replaceFirstChar { it.uppercase() }} impact",
                    style = MaterialTheme.typography.labelMedium,
                    color = f.status.color(dark),
                )
                Text(
                    when {
                        f.status !in Scoring.SCORED -> "Doesn't count toward your score"
                        pointsLost > 0 -> "Costs you about $pointsLost point${if (pointsLost == 1) "" else "s"}"
                        f.status == Status.PASS -> "Full points"
                        else -> "Costs you less than 1 point"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Text(f.guidance, style = MaterialTheme.typography.bodyMedium)
                f.fix?.let { fix ->
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { ctx.launchFix(fix) }) {
                        Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(fix.label)
                    }
                }
                if (f.apps.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider()
                    f.apps.take(MAX_APPS).forEach { app ->
                        TextButton(onClick = { ctx.openAppInfo(app.packageName) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(app.label, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    app.detail ?: app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (f.apps.size > MAX_APPS) {
                        Text("…and ${f.apps.size - MAX_APPS} more", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyFooter() {
    Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            "Everything is checked on this phone. This app has no internet permission, collects nothing and sends " +
                "nothing. Checks marked \"Check yourself\" are ones Android doesn't let apps read; they don't count " +
                "toward your score.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val MAX_APPS = 25

private fun Status.icon(): ImageVector = when (this) {
    Status.PASS -> Icons.Filled.CheckCircle
    Status.WARN -> Icons.Filled.Warning
    Status.FAIL -> Icons.Filled.Error
    Status.INFO -> Icons.Filled.Info
    Status.MANUAL, Status.UNKNOWN -> Icons.Filled.Search
}
