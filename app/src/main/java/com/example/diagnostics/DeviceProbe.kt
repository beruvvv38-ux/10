package com.example.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CheckStatus {
  PASS,
  EXPERIMENTAL_WARNING,
  MISSING_OR_BLOCKED,
}

data class NativeLibraryStatus(
  val fileName: String,
  val role: String,
  val present: Boolean,
  val sizeBytes: Long,
)

data class DeviceProbeReport(
  val timestampUtc: String,
  val deviceModel: String,
  val socHint: String,
  val androidVersion: String,
  val supportedAbis: List<String>,
  val isArm64: Boolean,
  val cpuFeatures: List<String>,
  val hasLseAtomics: Boolean,
  val cpuPartSummary: String,
  val vulkanApiVersionRaw: Int,
  val vulkanVersionFormatted: String,
  val vulkanHardwareLevel: Int,
  val hasKgslDevice: Boolean,
  val kgslGpuModel: String?,
  val totalRamMb: Long,
  val availableRamMb: Long,
  val freeStorageMb: Long,
  val nativeLibDir: String,
  val nativeLibraries: List<NativeLibraryStatus>,
  val cpuStatus: CheckStatus,
  val gpuStatus: CheckStatus,
  val engineStatus: CheckStatus,
  val notes: List<String>,
) {
  fun toExportText(): String = buildString {
    appendLine("CUZZ IV — LibertyRecompAndroid Compatibility & Stage Diagnostics")
    appendLine("Generated: $timestampUtc")
    appendLine("================================================================")
    appendLine("Device: $deviceModel (Android $androidVersion, API ${Build.VERSION.SDK_INT})")
    appendLine("SoC / Board: $socHint")
    appendLine("ABIs: ${supportedAbis.joinToString(", ")} (arm64=$isArm64)")
    appendLine("CPU Part Info: $cpuPartSummary")
    appendLine("CPU LSE Atomics (ARMv8.2-A FEAT_LSE): ${if (hasLseAtomics) "PRESENT" else "ABSENT (ARMv8.0-A)"}")
    appendLine("CPU Features: ${cpuFeatures.joinToString(" ")}")
    appendLine()
    appendLine("Vulkan System Feature Version: $vulkanVersionFormatted (raw=0x${vulkanApiVersionRaw.toString(16)}, level=$vulkanHardwareLevel)")
    appendLine("Adreno KGSL Node (/dev/kgsl-3d0): ${if (hasKgslDevice) "PRESENT" else "NOT FOUND"}")
    if (!kgslGpuModel.isNullOrBlank()) {
      appendLine("KGSL GPU Model: $kgslGpuModel")
    }
    appendLine()
    appendLine("Total RAM: $totalRamMb MB | Available RAM: $availableRamMb MB")
    appendLine("App Storage Free: $freeStorageMb MB")
    appendLine()
    appendLine("Native Library Directory: $nativeLibDir")
    for (lib in nativeLibraries) {
      val state = if (lib.present) "STAGED (${lib.sizeBytes} bytes)" else "NOT STAGED"
      appendLine("  - ${lib.fileName}: $state [${lib.role}]")
    }
    appendLine()
    appendLine("Assessments:")
    appendLine("  - CPU Compatibility: $cpuStatus")
    appendLine("  - Vulkan/GPU Readiness: $gpuStatus")
    appendLine("  - Engine Binary Staging: $engineStatus")
    if (notes.isNotEmpty()) {
      appendLine()
      appendLine("Diagnostic Findings:")
      for (note in notes) {
        appendLine("  * $note")
      }
    }
  }
}

object DeviceProbe {
  private val REQUIRED_ENGINE_LIBS =
    listOf(
      "libmain.so" to "Recompiled GTA IV PowerPC->C++ engine (SDL_main)",
      "librexruntime.so" to "ReXGlue Xbox 360 kernel, ASharedMemory & AAudio",
      "librexgpu-gta4-native.so" to "Vulkan 1.2 native renderer plugin",
      "libliberty_install.so" to "Xbox 360 ISO & TU8 inspector/installer",
      "libSDL3.so" to "SDL3 Android window, input & audio layer",
      "libvulkan.so" to "libadrenotools Vulkan driver proxy",
      "libmain_hook.so" to "libadrenotools main hook",
      "libhook_impl.so" to "libadrenotools KGSL/file hook implementation",
      "libc++_shared.so" to "NDK r29 C++ runtime (std::jthread)",
    )

  fun inspect(context: Context): DeviceProbeReport {
    val cpuInfoText = readTextSafe("/proc/cpuinfo")
    val features = parseCpuFeatures(cpuInfoText)
    val hasLse = features.contains("atomics")
    val cpuPart = parseCpuPartSummary(cpuInfoText)

    val abis = Build.SUPPORTED_ABIS.toList()
    val isArm64 = Build.SUPPORTED_64_BIT_ABIS.any { it == "arm64-v8a" }

    val pm = context.packageManager
    val vulkanVersionRaw = featureVersion(pm, PackageManager.FEATURE_VULKAN_HARDWARE_VERSION)
    val vulkanLevel = featureVersion(pm, PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
    val vulkanFormatted = formatVulkanVersion(vulkanVersionRaw)

    val hasKgsl = File("/dev/kgsl-3d0").exists() || File("/sys/class/kgsl").exists()
    val kgslModel =
      readTextSafe("/sys/class/kgsl/kgsl-3d0/gpu_model")
        .trim()
        .ifEmpty { null }

    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am.getMemoryInfo(memInfo)
    val totalRamMb = memInfo.totalMem / (1024L * 1024L)
    val availRamMb = memInfo.availMem / (1024L * 1024L)

    val filesDir = context.getExternalFilesDir(null) ?: context.filesDir
    val stat = StatFs(filesDir.absolutePath)
    val freeStorageMb = stat.availableBytes / (1024L * 1024L)

    val nativeDir = context.applicationInfo.nativeLibraryDir
    val libStatuses =
      REQUIRED_ENGINE_LIBS.map { (name, role) ->
        val file = File(nativeDir, name)
        NativeLibraryStatus(
          fileName = name,
          role = role,
          present = file.isFile,
          sizeBytes = if (file.isFile) file.length() else 0L,
        )
      }

    val notes = mutableListOf<String>()
    val cpuStatus =
      when {
        !isArm64 -> {
          notes += "Device lacks arm64-v8a ABI; LibertyRecomp requires 64-bit ARM."
          CheckStatus.MISSING_OR_BLOCKED
        }
        !hasLse -> {
          notes +=
            "CPU lacks ARMv8.2-A FEAT_LSE ('atomics' flag absent). Upstream -march=armv8.2-a builds crash with SIGILL on ARMv8.0-A (e.g. Snapdragon 680 Cortex-A73/A53). Use the Stage 2 armv8-a cloud build profile."
          CheckStatus.EXPERIMENTAL_WARNING
        }
        else -> CheckStatus.PASS
      }

    val isVulkan12 = vulkanVersionRaw >= 0x00402000
    val gpuStatus =
      when {
        vulkanVersionRaw == 0 -> {
          notes += "No Vulkan hardware feature reported by Android PackageManager."
          CheckStatus.MISSING_OR_BLOCKED
        }
        !isVulkan12 && hasKgsl -> {
          notes +=
            "Stock driver exposes Vulkan $vulkanFormatted (< 1.2). Renderer requires Vulkan 1.2 via libadrenotools + Mesa Turnip on KGSL."
          CheckStatus.EXPERIMENTAL_WARNING
        }
        !isVulkan12 -> {
          notes +=
            "Device reports Vulkan $vulkanFormatted (< 1.2) and no Adreno KGSL node; native renderer requires Vulkan 1.2."
          CheckStatus.MISSING_OR_BLOCKED
        }
        kgslModel?.contains("610") == true -> {
          notes +=
            "Adreno 610 detected: classified Experimental by LibertyRecompAndroid; expect low frame rates (< 30 FPS)."
          CheckStatus.EXPERIMENTAL_WARNING
        }
        else -> CheckStatus.PASS
      }

    val allLibsPresent = libStatuses.all { it.present }
    val engineStatus =
      if (allLibsPresent) {
        CheckStatus.PASS
      } else {
        notes +=
          "Stage 3/4 native engine libraries are not bundled yet. Run the GitHub Actions workflow (.github/workflows/build-cuzz-iv.yml) to compile LibertyRecompAndroid with NDK r29."
        CheckStatus.MISSING_OR_BLOCKED
      }

    val socHint =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL} (${Build.BOARD}/${Build.HARDWARE})"
      } else {
        "${Build.BOARD}/${Build.HARDWARE}"
      }

    val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).format(Date())
    return DeviceProbeReport(
      timestampUtc = stamp,
      deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
      socHint = socHint,
      androidVersion = Build.VERSION.RELEASE ?: "?",
      supportedAbis = abis,
      isArm64 = isArm64,
      cpuFeatures = features,
      hasLseAtomics = hasLse,
      cpuPartSummary = cpuPart,
      vulkanApiVersionRaw = vulkanVersionRaw,
      vulkanVersionFormatted = vulkanFormatted,
      vulkanHardwareLevel = vulkanLevel,
      hasKgslDevice = hasKgsl,
      kgslGpuModel = kgslModel,
      totalRamMb = totalRamMb,
      availableRamMb = availRamMb,
      freeStorageMb = freeStorageMb,
      nativeLibDir = nativeDir,
      nativeLibraries = libStatuses,
      cpuStatus = cpuStatus,
      gpuStatus = gpuStatus,
      engineStatus = engineStatus,
      notes = notes,
    )
  }

  private fun featureVersion(pm: PackageManager, featureName: String): Int {
    val features = pm.systemAvailableFeatures
    for (info in features) {
      if (info.name == featureName) {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) info.version else 0
      }
    }
    return 0
  }

  private fun formatVulkanVersion(raw: Int): String {
    if (raw == 0) return "Unavailable"
    val major = (raw ushr 22) and 0x7F
    val minor = (raw ushr 12) and 0x3FF
    val patch = raw and 0xFFF
    return "$major.$minor.$patch"
  }

  private fun parseCpuFeatures(cpuInfo: String): List<String> {
    val line =
      cpuInfo.lineSequence().firstOrNull { it.trimStart().startsWith("Features") } ?: return emptyList()
    return line.substringAfter(':', "").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
  }

  private fun parseCpuPartSummary(cpuInfo: String): String {
    val implementers =
      cpuInfo.lineSequence()
        .filter { it.trimStart().startsWith("CPU implementer") }
        .map { it.substringAfter(':').trim() }
        .distinct()
        .toList()
    val parts =
      cpuInfo.lineSequence()
        .filter { it.trimStart().startsWith("CPU part") }
        .map { it.substringAfter(':').trim() }
        .distinct()
        .toList()
    return if (parts.isEmpty()) "Unavailable" else "impl=${implementers.joinToString(",")} parts=${parts.joinToString(",")}"
  }

  private fun readTextSafe(path: String): String =
    try {
      File(path).takeIf { it.canRead() }?.readText() ?: ""
    } catch (_: Throwable) {
      ""
    }
}
