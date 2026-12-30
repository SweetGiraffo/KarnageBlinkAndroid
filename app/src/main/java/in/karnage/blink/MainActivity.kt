package `in`.karnage.blink

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import `in`.karnage.blink.hid.AccessoryBatteryTracker
import `in`.karnage.blink.hid.BleBatteryService
import `in`.karnage.blink.hid.T331NotificationService
import `in`.karnage.blink.hid.T331Protocol
import `in`.karnage.blink.hid.T331UsbService
import `in`.karnage.blink.model.ConnectionKind
import `in`.karnage.blink.model.DeviceUiState
import `in`.karnage.blink.model.MouseProfile
import `in`.karnage.blink.model.WidgetStateStore
import `in`.karnage.blink.ui.KarnageTheme
import `in`.karnage.blink.ui.MainScreen
import `in`.karnage.blink.widget.KarnageWidgetUpdater
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var uiState by mutableStateOf(DeviceUiState())
    private lateinit var usbService: T331UsbService
    private lateinit var bleService: BleBatteryService
    private lateinit var accessoryTracker: AccessoryBatteryTracker
    private var lastConnKind: ConnectionKind = ConnectionKind.DISCONNECTED

    private val btPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        bleService.readPairedBattery()
    }

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        T331NotificationService.ensureChannels(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        usbService = T331UsbService(
            context = this,
            onConnectionChanged = { kind, msg ->
                runOnUiThread {
                    val prev = lastConnKind
                    lastConnKind = kind
                    uiState = uiState.copy(connectionKind = kind, lastActivity = msg)
                    syncWidgetsAndStatus()

                    if (prev != kind) {
                        if (kind == ConnectionKind.USB_WIRED || kind == ConnectionKind.WIRELESS_24G) {
                            T331NotificationService.postConnectionNotification(this, true, kind.label, uiState.batteryPercent)
                        } else if (kind == ConnectionKind.DISCONNECTED &&
                            (prev == ConnectionKind.USB_WIRED || prev == ConnectionKind.WIRELESS_24G)
                        ) {
                            T331NotificationService.postConnectionNotification(this, false, kind.label, -1)
                        }
                    }
                }
            },
            onInfoReceived = { info ->
                runOnUiThread {
                    uiState = uiState.copy(
                        batteryPercent = info.batteryPercent,
                        isCharging = info.isCharging,
                        firmwareText = info.fwText,
                    )
                    syncWidgetsAndStatus()
                }
            },
            onDpiChanged = { stageIdx, count ->
                runOnUiThread {
                    val p = uiState.profile.copy(activeDpiIndex = stageIdx, dpiCount = count)
                    val stage = p.dpiStages.getOrNull(stageIdx)
                    uiState = uiState.copy(
                        profile = p,
                        lastActivity = "DPI Changed: ${stage?.value ?: "?"} (Stage ${stageIdx + 1}/$count)"
                    )
                    if (stage != null) {
                        T331NotificationService.postDpiNotification(this, stage.value, stageIdx + 1, count, stage.colorHex)
                    }
                    syncWidgetsAndStatus()
                }
            },
            onLog = { msg ->
                runOnUiThread {
                    uiState = uiState.copy(lastActivity = msg)
                }
            },
        )

        bleService = BleBatteryService(
            context = this,
            onBatteryRead = { percent, name ->
                runOnUiThread {
                    val kind = if (uiState.connectionKind == ConnectionKind.DISCONNECTED) {
                        ConnectionKind.BLUETOOTH_LE
                    } else {
                        uiState.connectionKind
                    }
                    uiState = uiState.copy(
                        connectionKind = kind,
                        batteryPercent = percent,
                        lastActivity = "Live BLE Battery: $percent% ($name)",
                    )
                    syncWidgetsAndStatus()
                }
            },
            onLog = { msg ->
                runOnUiThread { uiState = uiState.copy(lastActivity = msg) }
            },
        )

        accessoryTracker = AccessoryBatteryTracker(
            context = this,
            onUpdated = {
                lifecycleScope.launch {
                    KarnageWidgetUpdater.updateAllWidgets(this@MainActivity)
                }
            }
        )
        accessoryTracker.register()

        usbService.register()
        usbService.scanAndConnect()
        syncWidgetsAndStatus()

        setContent {
            KarnageTheme {
                MainScreen(
                    state = uiState,
                    onScanUsb = { usbService.scanAndConnect() },
                    onReadBleBattery = { requestBleAndRead() },
                    onPing = { usbService.sendPacket(T331Protocol.getDeviceInfo(), "GetDeviceInfo (0x10)") },
                    onUpdateProfile = { newProfile, reason -> applyProfileUpdate(newProfile, reason) },
                    onRestoreFactory = {
                        uiState = uiState.copy(profile = MouseProfile())
                        usbService.sendPacket(T331Protocol.restoreFactory(), "Restore Factory (0x0F)")
                        syncWidgetsAndStatus()
                    },
                    onTestDpiNotification = {
                        val stage = uiState.profile.dpiStages.getOrNull(uiState.profile.activeDpiIndex)
                            ?: uiState.profile.dpiStages.first()
                        T331NotificationService.postDpiNotification(
                            this, stage.value, uiState.profile.activeDpiIndex + 1, uiState.profile.dpiCount, stage.colorHex
                        )
                    },
                )
            }
        }
    }

    private fun syncWidgetsAndStatus() {
        WidgetStateStore.save(this, uiState)
        if (::accessoryTracker.isInitialized) {
            val usbConn = uiState.connectionKind == ConnectionKind.USB_WIRED || uiState.connectionKind == ConnectionKind.WIRELESS_24G
            accessoryTracker.updateKarnageUsb(usbConn, uiState.batteryPercent, uiState.isCharging)
        }
        T331NotificationService.updateStatus(
            this,
            uiState.connectionKind.label,
            uiState.batteryPercent,
            uiState.isCharging,
        )
        lifecycleScope.launch {
            KarnageWidgetUpdater.updateAllWidgets(this@MainActivity)
        }
    }

    private fun applyProfileUpdate(newProfile: MouseProfile, reason: String) {
        uiState = uiState.copy(profile = newProfile)
        when (reason) {
            "dpi" -> usbService.sendPacket(T331Protocol.setDpi(newProfile), "DPI (0x03)")
            "dpi_colors" -> usbService.sendPacket(T331Protocol.setDpiColors(newProfile), "DPI Colors (0x04)")
            "rate" -> usbService.sendPacket(T331Protocol.setReportRate(newProfile.reportRateHz), "Rate (0x02)")
            "light" -> usbService.sendPacket(T331Protocol.setLighting(newProfile.lighting), "Lighting (0x05)")
            "sleep" -> usbService.sendPacket(T331Protocol.setSleep(newProfile), "Sleep (0x07)")
            "keys" -> usbService.sendPacket(T331Protocol.setKeyMappings(newProfile), "Keys (0x09)")
        }
        syncWidgetsAndStatus()
    }

    private fun requestBleAndRead() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            btPermLauncher.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN,
                )
            )
        } else {
            bleService.readPairedBattery()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        usbService.unregister()
        bleService.close()
        accessoryTracker.unregister()
    }
}
