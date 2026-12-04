package com.chessshovel.android

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.chessshovel.android.service.OverlayService
import com.chessshovel.android.ui.theme.*

class MainActivity : ComponentActivity() {

    private val projectionManager by lazy {
        getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    }

    // Permission state
    private var overlayGranted  = mutableStateOf(false)
    private var captureGranted  = mutableStateOf(false)
    private var notifGranted    = mutableStateOf(false)
    private var serviceRunning  = mutableStateOf(false)

    private var projCode = -1
    private var projData: Intent? = null

    private val captureResult = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            projCode = result.resultCode
            projData = result.data
            captureGranted.value = true
            startOverlayService()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        checkPermissions()
        setContent {
            ChessShovelTheme {
                OnboardingScreen(
                    overlayGranted  = overlayGranted.value,
                    captureGranted  = captureGranted.value,
                    notifGranted    = notifGranted.value,
                    serviceRunning  = serviceRunning.value,
                    onRequestOverlay    = ::requestOverlayPermission,
                    onRequestCapture    = ::requestCapturePermission,
                    onRequestNotif      = ::requestNotifPermission,
                    onLaunchService     = ::launchService,
                    onStopService       = ::stopService,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        checkPermissions()
    }

    private fun checkPermissions() {
        overlayGranted.value  = Settings.canDrawOverlays(this)
        notifGranted.value    = if (Build.VERSION.SDK_INT >= 33)
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        else true
    }

    private fun requestOverlayPermission() {
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")))
    }

    private fun requestCapturePermission() {
        captureResult.launch(projectionManager.createScreenCaptureIntent())
    }

    private fun requestNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
        }
    }

    private fun launchService() {
        if (!captureGranted.value) {
            requestCapturePermission()
        } else {
            startOverlayService()
        }
    }

    private fun startOverlayService() {
        val intent = Intent(this, OverlayService::class.java).apply {
            action = OverlayService.ACTION_START
            putExtra(OverlayService.EXTRA_PROJECTION_CODE, projCode)
            putExtra(OverlayService.EXTRA_PROJECTION_DATA, projData)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        serviceRunning.value = true
        // Minimize to send user back to chess app
        moveTaskToBack(true)
    }

    private fun stopService() {
        startService(Intent(this, OverlayService::class.java).apply {
            action = OverlayService.ACTION_STOP
        })
        serviceRunning.value = false
    }
}

// ── Onboarding / launcher UI ─────────────────────────────────────

@Composable
private fun OnboardingScreen(
    overlayGranted: Boolean,
    captureGranted: Boolean,
    notifGranted: Boolean,
    serviceRunning: Boolean,
    onRequestOverlay: () -> Unit,
    onRequestCapture: () -> Unit,
    onRequestNotif: () -> Unit,
    onLaunchService: () -> Unit,
    onStopService: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BrandBG0),
        contentAlignment = Alignment.Center,
    ) {
        // Particle canvas placeholder (ambient bg effect)
        Column(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {

            Spacer(Modifier.height(48.dp))

            // ── Logo / title ─────────────────────────────────────
            Text("♟", fontSize = 64.sp)
            Text(
                "ChessShovel",
                fontSize = 32.sp, fontWeight = FontWeight.Bold, color = TextPrimary
            )
            Text(
                "Stockfish 19 · Maia · Board Lens",
                fontSize = 14.sp, color = TextSecondary
            )

            Spacer(Modifier.height(8.dp))

            // ── Permission cards ──────────────────────────────────
            PermCard(
                icon = "⬛",
                title = "Screen Overlay",
                desc = "Draw move hints on top of your chess app",
                granted = overlayGranted,
                onClick = onRequestOverlay,
            )
            PermCard(
                icon = "📷",
                title = "Screen Capture",
                desc = "Read the board position from your screen",
                granted = captureGranted,
                onClick = onRequestCapture,
            )
            PermCard(
                icon = "🔔",
                title = "Notifications",
                desc = "Keep the service running in background",
                granted = notifGranted,
                onClick = onRequestNotif,
            )

            Spacer(Modifier.height(8.dp))

            // ── Launch / Stop button ──────────────────────────────
            val allGranted = overlayGranted && notifGranted
            if (!serviceRunning) {
                Button(
                    onClick = onLaunchService,
                    enabled = allGranted,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandGlowA,
                        disabledContainerColor = BrandBG2,
                    ),
                ) {
                    Text(
                        if (allGranted) "Launch Overlay" else "Grant Permissions First",
                        fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Button(
                    onClick = onStopService,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandDanger),
                ) {
                    Text("Stop Overlay", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = { /* minimise handled after service starts */ },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, BrandGlowB),
                ) {
                    Text("Back to Chess App", color = BrandGlowB, fontSize = 14.sp)
                }
            }

            // Status dot
            if (serviceRunning) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(Modifier.size(8.dp).background(BrandSafe, RoundedCornerShape(4.dp)))
                    Text("Overlay active", color = BrandSafe, fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun PermCard(
    icon: String,
    title: String,
    desc: String,
    granted: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (granted) BrandSafe.copy(alpha = 0.08f) else BrandBG1,
                RoundedCornerShape(16.dp)
            )
            .border(
                1.dp,
                if (granted) BrandSafe.copy(alpha = 0.4f) else GlassStroke,
                RoundedCornerShape(16.dp)
            )
            .clickable(enabled = !granted, onClick = onClick)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(icon, fontSize = 24.sp)
                Column {
                    Text(title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(desc, color = TextSecondary, fontSize = 12.sp)
                }
            }
            Text(
                if (granted) "✓" else "→",
                color = if (granted) BrandSafe else BrandGlowA,
                fontSize = 20.sp, fontWeight = FontWeight.Bold
            )
        }
    }
}
