package com.example.afrina.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.AfrinaSurfaceCard
import com.example.afrina.core.model.DevTask

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapabilitiesMenuSheet(
    uiState: DashboardUiState,
    onConfigurePasscode: (String) -> Unit,
    onUnlockFounder: (String) -> Unit,
    onRevokeSession: () -> Unit,
    onResolveGatewayApproval: (String, Boolean) -> Unit,
    onResolveAgentApproval: (String, Boolean) -> Unit,
    onActivateCandidate: (String) -> Unit,
    onRollbackCandidate: (String) -> Unit,
    onCancelMission: (String) -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onNavigateProjects: () -> Unit,
    onNavigateAgents: () -> Unit,
    onNavigatePipelines: () -> Unit,
    onOpenExternalApiHub: () -> Unit,
    onOpenGuide: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.testTag("capabilities_menu_sheet"),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Menu,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column {
                            Text(
                                text = "منوی قابلیت‌ها و مدیریت سیستم ویرا",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "دسترسی به تنظیمات امنیتی، تأییدیه‌ها و وضعیت سرویس‌ها",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        Text("بستن")
                    }
                }
            }

            // Quick Hub Shortcuts
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenExternalApiHub()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Outlined.Hub, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("درگاه API")
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenGuide()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("راهنماها")
                    }
                }
            }

            // 1. Founder Passcode & Identity Card
            item {
                FounderWelcomeAndAuthCard(
                    uiState = uiState,
                    onConfigurePasscode = onConfigurePasscode,
                    onUnlockFounder = onUnlockFounder,
                    onRevokeSession = onRevokeSession,
                )
            }

            // 2. Approvals, Missions & Engineering Candidates
            item {
                FounderApprovalsAndMissionsCard(
                    gatewayApprovals = uiState.gatewaySnapshot.pendingApprovals,
                    agentApprovals = uiState.pendingApprovals,
                    candidates = uiState.engineeringCandidates,
                    isFounderVerified = uiState.gatewaySnapshot.isFounderVerified,
                    onResolveGatewayApproval = onResolveGatewayApproval,
                    onResolveAgentApproval = onResolveAgentApproval,
                    onActivateCandidate = onActivateCandidate,
                    onRollbackCandidate = onRollbackCandidate,
                    activeMissions = uiState.assistantState.activeMissions,
                    onCancelMission = onCancelMission,
                )
            }

            // 3. Honest Service Diagnostics
            item {
                ExternalServiceTruthCard(
                    diagnostics = uiState.assistantState.serviceDiagnostics,
                    onRefresh = onRefreshDiagnostics,
                )
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
