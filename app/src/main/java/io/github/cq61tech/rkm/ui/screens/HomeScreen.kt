package io.github.cq61tech.rkm.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.cq61tech.rkm.data.RkmStrings
import io.github.cq61tech.rkm.root.KernelBridge
import io.github.cq61tech.rkm.root.LiveTelemetry
import io.github.cq61tech.rkm.ui.components.SkyQuoteBanner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    strings: RkmStrings,
    bottomPadding: Dp,
    onShowMessage: (String) -> Unit
) {
    var telemetry by remember { mutableStateOf(LiveTelemetry()) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        telemetry = KernelBridge.readTelemetry()
        while (true) {
            delay(2000)
            if (!listState.isScrollInProgress) {
                telemetry = KernelBridge.readTelemetry()
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "banner") {
            SkyQuoteBanner(quote = strings.skyQuote)
        }

        item(key = "status") {
            SectionCard(title = strings.kernelStatus, icon = Icons.Rounded.DeveloperBoard) {
                Text(
                    text = telemetry.kernelVersion,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Exynos 9810  |  CPUs: ${telemetry.onlineCpus}  |  I/O: ${telemetry.ioScheduler}  |  ZRAM: ${telemetry.zramCompAlgo}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item(key = "profiles") {
            SectionCard(title = strings.quickProfiles, icon = Icons.Rounded.Bolt) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileButton(
                        label = strings.profileBalanced,
                        icon = Icons.Rounded.Balance,
                        modifier = Modifier.weight(1f)
                    ) {
                        scope.launch {
                            KernelBridge.applyProfile("balanced")
                            telemetry = KernelBridge.readTelemetry()
                            onShowMessage("${strings.profileBalanced}: ${strings.applied}")
                        }
                    }
                    ProfileButton(
                        label = strings.profilePerformance,
                        icon = Icons.Rounded.Bolt,
                        modifier = Modifier.weight(1f)
                    ) {
                        scope.launch {
                            KernelBridge.applyProfile("performance")
                            telemetry = KernelBridge.readTelemetry()
                            onShowMessage("${strings.profilePerformance}: ${strings.applied}")
                        }
                    }
                    ProfileButton(
                        label = strings.profileBattery,
                        icon = Icons.Rounded.BatteryChargingFull,
                        modifier = Modifier.weight(1f)
                    ) {
                        scope.launch {
                            KernelBridge.applyProfile("battery")
                            telemetry = KernelBridge.readTelemetry()
                            onShowMessage("${strings.profileBattery}: ${strings.applied}")
                        }
                    }
                }
            }
        }

        item(key = "cpu") {
            SectionCard(title = "CPU", icon = Icons.Rounded.Speed) {
                MetricBarRow(
                    label = "Big (CPU 4-7)",
                    valueText = "${telemetry.bigCurMhz} / ${telemetry.bigMaxMhz} MHz",
                    fraction = (telemetry.bigCurMhz / 2886f).coerceIn(0f, 1f)
                )
                Spacer(Modifier.height(12.dp))
                MetricBarRow(
                    label = "LITTLE (CPU 0-3)",
                    valueText = "${telemetry.littleCurMhz} / ${telemetry.littleMaxMhz} MHz",
                    fraction = (telemetry.littleCurMhz / 1950f).coerceIn(0f, 1f)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Governor: ${telemetry.bigGovernor}  |  Up limit: ${telemetry.schedutilUpLimit} us",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item(key = "gpu_thermals") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "GPU",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${telemetry.gpuCurMhz} MHz",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${strings.lockLabel}: ${telemetry.gpuMaxLockMhz}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Thermostat,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                strings.thermals,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${telemetry.socTempC}°C",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${strings.batteryShort}: ${"%.1f".format(telemetry.batteryTempC)}°C",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "ram") {
            SectionCard(title = "RAM & ZRAM", icon = Icons.Rounded.Memory) {
                val ramFraction = if (telemetry.ramTotalMb > 0) {
                    (telemetry.ramUsedMb.toFloat() / telemetry.ramTotalMb).coerceIn(0f, 1f)
                } else 0f
                MetricBarRow(
                    label = strings.memoryLabel,
                    valueText = "${telemetry.ramUsedMb} / ${telemetry.ramTotalMb} MB",
                    fraction = ramFraction
                )
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun ProfileButton(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 8.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun MetricBarRow(
    label: String,
    valueText: String,
    fraction: Float
) {
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "metricBar"
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Text(
            valueText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }
    Spacer(Modifier.height(6.dp))
    LinearProgressIndicator(
        progress = { animatedFraction },
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp),
        strokeCap = StrokeCap.Round
    )
}
