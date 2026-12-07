package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.diagnostics.CheckStatus
import com.example.diagnostics.DeviceProbe
import com.example.diagnostics.DeviceProbeReport
import com.example.ui.theme.CuzzIvTheme
import com.example.ui.theme.LibertyAsphalt
import com.example.ui.theme.LibertyConcrete
import com.example.ui.theme.StatusCritical
import com.example.ui.theme.StatusVerified
import com.example.ui.theme.StatusWarning

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      CuzzIvTheme {
        StageFoundationScreen()
      }
    }
  }
}

private data class BuildStageItem(
  val stageNumber: Int,
  val title: String,
  val statusLabel: String,
  val completed: Boolean,
)

private val BUILD_STAGES =
  listOf(
    BuildStageItem(1, "Inspect & verify LibertyRecompAndroid repository", "VERIFIED", true),
    BuildStageItem(2, "Establish reproducible Linux cloud build pipeline", "READY", true),
    BuildStageItem(3, "Build unmodified LibertyRecompAndroid engine", "PENDING CI", false),
    BuildStageItem(4, "Integrate staged ARM64 engine & SDL3 into CUZZ IV", "PENDING", false),
    BuildStageItem(5, "Implement GTA IV interface & SAF game-data installer", "PENDING", false),
    BuildStageItem(6, "Wire native crash, Vulkan & driver diagnostics", "PENDING", false),
    BuildStageItem(7, "Compile, test & package release ARM64 APK", "PENDING", false),
  )

@Composable
fun StageFoundationScreen() {
  val context = LocalContext.current
  var report by remember { mutableStateOf(DeviceProbe.inspect(context)) }

  val exportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
      if (uri != null) {
        try {
          context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(report.toExportText().toByteArray(Charsets.UTF_8))
          }
          Toast.makeText(context, context.getString(R.string.export_success), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
          Toast.makeText(
            context,
            context.getString(R.string.export_failed, e.message ?: "unknown error"),
            Toast.LENGTH_LONG,
          ).show()
        }
      }
    }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(LibertyConcrete, LibertyAsphalt, LibertyAsphalt)
            )
          )
          .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        item {
          Spacer(modifier = Modifier.height(8.dp))
          HeaderBanner(report = report)
        }

        item {
          ActionRow(
            onRefresh = { report = DeviceProbe.inspect(context) },
            onExport = { exportLauncher.launch("cuzz_iv_stage1_diagnostics.txt") },
          )
        }

        item { HardwareTelemetryCard(report = report) }

        item { NativeLibraryStagingCard(report = report) }

        item { StageProgressCard() }

        item { Spacer(modifier = Modifier.height(16.dp)) }
      }
    }
  }
}

@Composable
private fun HeaderBanner(report: DeviceProbeReport) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    shape = RoundedCornerShape(12.dp),
  ) {
    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.displaySmall,
          color = MaterialTheme.colorScheme.primary,
        )
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(6.dp),
        ) {
          Text(
            text = stringResource(R.string.stage_badge),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
      }
      Text(
        text = stringResource(R.string.header_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Text(
        text = "${report.deviceModel} • Android ${report.androidVersion}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
private fun ActionRow(onRefresh: () -> Unit, onExport: () -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    OutlinedButton(
      onClick = onRefresh,
      modifier = Modifier.weight(1f).testTag("refresh_probe_button"),
      shape = RoundedCornerShape(8.dp),
    ) {
      Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(8.dp))
      Text(stringResource(R.string.action_rescan))
    }
    Button(
      onClick = onExport,
      modifier = Modifier.weight(1f).testTag("export_diagnostics_button"),
      shape = RoundedCornerShape(8.dp),
      colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
    ) {
      Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(8.dp))
      Text(stringResource(R.string.action_export_txt))
    }
  }
}

@Composable
private fun HardwareTelemetryCard(report: DeviceProbeReport) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    shape = RoundedCornerShape(12.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          Icons.Default.Memory,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.section_hardware_probe),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      TelemetryRow("ABIs", report.supportedAbis.joinToString(", "), if (report.isArm64) CheckStatus.PASS else CheckStatus.MISSING_OR_BLOCKED)
      TelemetryRow("CPU ISA (FEAT_LSE)", if (report.hasLseAtomics) "ARMv8.2-A LSE present" else "ARMv8.0-A (no FEAT_LSE)", report.cpuStatus)
      TelemetryRow("System Vulkan", report.vulkanVersionFormatted, report.gpuStatus)
      TelemetryRow("Adreno KGSL", if (report.hasKgslDevice) (report.kgslGpuModel ?: "/dev/kgsl-3d0 present") else "Not present", if (report.hasKgslDevice) CheckStatus.PASS else CheckStatus.EXPERIMENTAL_WARNING)
      TelemetryRow("RAM / Free Storage", "${report.totalRamMb} MB RAM • ${report.freeStorageMb} MB free", CheckStatus.PASS)

      if (report.notes.isNotEmpty()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        for (note in report.notes) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            Icon(
              Icons.Default.Warning,
              contentDescription = null,
              tint = StatusWarning,
              modifier = Modifier.size(16.dp).padding(top = 2.dp),
            )
            Text(
              text = note,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TelemetryRow(label: String, value: String, status: CheckStatus) {
  val color =
    when (status) {
      CheckStatus.PASS -> StatusVerified
      CheckStatus.EXPERIMENTAL_WARNING -> StatusWarning
      CheckStatus.MISSING_OR_BLOCKED -> StatusCritical
    }
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(text = value, style = MaterialTheme.typography.bodySmall, color = color)
  }
}

@Composable
private fun NativeLibraryStagingCard(report: DeviceProbeReport) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    shape = RoundedCornerShape(12.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          Icons.Default.Build,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.section_engine_libs),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      for (lib in report.nativeLibraries) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(text = lib.fileName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Text(text = lib.role, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          StatusChip(
            label = if (lib.present) "STAGED" else "PENDING",
            color = if (lib.present) StatusVerified else StatusWarning,
          )
        }
      }
    }
  }
}

@Composable
private fun StageProgressCard() {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    shape = RoundedCornerShape(12.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = stringResource(R.string.section_stage_tracker),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      for (stage in BUILD_STAGES) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = if (stage.completed) Icons.Default.CheckCircle else Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = if (stage.completed) StatusVerified else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "Stage ${stage.stageNumber}: ${stage.title}",
            style = MaterialTheme.typography.bodyMedium,
            color = if (stage.completed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
          )
          StatusChip(
            label = stage.statusLabel,
            color = if (stage.completed) StatusVerified else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun StatusChip(label: String, color: Color) {
  Surface(
    color = color.copy(alpha = 0.14f),
    shape = RoundedCornerShape(4.dp),
    border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = color,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
    )
  }
}
