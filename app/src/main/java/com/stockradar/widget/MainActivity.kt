package com.stockradar.widget

import android.appwidget.AppWidgetManager
import android.Manifest
import android.annotation.SuppressLint
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import com.stockradar.widget.notify.BreakoutNotifier
import com.stockradar.widget.notify.DividendNotifier
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import com.stockradar.widget.data.SnapshotUpdater
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stockradar.widget.ui.StockRadarWidgetReceiver
import com.stockradar.widget.worker.StockSyncWorker

class MainActivity : ComponentActivity() {

    private val status = mutableStateOf("")
    private val backgroundAllowed = mutableStateOf(false)
    private val alertsOn = mutableStateOf(false)
    private val dividendAlertsOn = mutableStateOf(false)

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) BreakoutNotifier.setEnabled(this, true)
            refreshAlertState()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        StockSyncWorker.schedulePeriodic(this)

        setContent {
            SetupScreen(
                status = status.value,
                version = appVersion(),
                backgroundAllowed = backgroundAllowed.value,
                onAllowBackground = { requestBackgroundUpdates() },
                onOpenAppSettings = { openAppSettings() },
                alertsOn = alertsOn.value,
                onToggleAlerts = { on -> toggleAlerts(on) },
                onTestAlert = { testAlert() },
                dividendAlertsOn = dividendAlertsOn.value,
                onToggleDividendAlerts = { on -> toggleDividendAlerts(on) },
                onPinWidget = { pinWidgetToHome() },
                onRefreshNow = { refreshInForeground() }
            )
        }
        refreshInForeground()
        if (BreakoutNotifier.isEnabled(this) && !BreakoutNotifier.hasPermission(this)) {
            askNotificationPermission()
        }
    }

    private fun refreshAlertState() {
        val permitted = BreakoutNotifier.hasPermission(this)
        alertsOn.value = BreakoutNotifier.isEnabled(this) && permitted
        dividendAlertsOn.value = DividendNotifier.isEnabled(this) && permitted
    }

    private fun toggleDividendAlerts(on: Boolean) {
        DividendNotifier.setEnabled(this, on)
        if (on && !BreakoutNotifier.hasPermission(this)) askNotificationPermission()
        refreshAlertState()
        if (on) refreshInForeground()   // check right away against current yields
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun toggleAlerts(on: Boolean) {
        BreakoutNotifier.setEnabled(this, on)
        if (on && !BreakoutNotifier.hasPermission(this)) askNotificationPermission()
        refreshAlertState()
    }

    private fun testAlert() {
        if (!BreakoutNotifier.hasPermission(this)) {
            askNotificationPermission()
            return
        }
        BreakoutNotifier.sendTest(this, null)
        if (DividendNotifier.isEnabled(this)) DividendNotifier.sendTest(this)
    }

    // Fetch while the app is on screen, so OEM background-network limits don't apply.
    private fun refreshInForeground() {
        status.value = "กำลังดึงราคาหุ้นล่าสุด..."
        lifecycleScope.launch {
            val snapshot = runCatching { SnapshotUpdater.refresh(this@MainActivity) }
            status.value = snapshot.fold(
                onSuccess = {
                    if (it.isSampleFallback) "ดึงราคาไม่สำเร็จ: ${it.errorMessage}"
                    else "อัปเดตแล้ว ${it.picks.size} ตัว • ${it.updatedAtLabel}"
                },
                onFailure = { "เกิดข้อผิดพลาด: ${it.javaClass.simpleName} ${it.message.orEmpty().take(80)}" }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        backgroundAllowed.value = isIgnoringBatteryOptimizations()
        refreshAlertState()
    }

    private fun isIgnoringBatteryOptimizations(): Boolean =
        (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)

    // Shows the system "Allow app to always run in background?" dialog.
    @SuppressLint("BatteryLife")
    private fun requestBackgroundUpdates() {
        val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(Uri.parse("package:$packageName"))
        val ok = runCatching { startActivity(request) }.isSuccess
        if (!ok) openAppSettings()
    }

    private fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.parse("package:$packageName"))
        runCatching { startActivity(intent) }
        Toast.makeText(
            this,
            "เลือก การใช้แบตเตอรี่ → เปิด อนุญาตกิจกรรมเบื้องหลัง",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun appVersion(): String =
        runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "?"

    private fun pinWidgetToHome() {
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, StockRadarWidgetReceiver::class.java)
        if (manager.isRequestPinAppWidgetSupported) {
            manager.requestPinAppWidget(provider, null, null)
        } else {
            Toast.makeText(
                this,
                "กดค้างหน้าจอโฮม → Widgets → เลือก Stock Radar",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}

@Composable
private fun SetupScreen(
    status: String,
    version: String,
    backgroundAllowed: Boolean,
    onAllowBackground: () -> Unit,
    onOpenAppSettings: () -> Unit,
    alertsOn: Boolean,
    onToggleAlerts: (Boolean) -> Unit,
    onTestAlert: () -> Unit,
    dividendAlertsOn: Boolean,
    onToggleDividendAlerts: (Boolean) -> Unit,
    onPinWidget: () -> Unit,
    onRefreshNow: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B1120))
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "● STOCK RADAR",
            color = Color(0xFF10B981),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Widget รายงานหุ้นน่าลงทุน (SET + US)",
            color = Color(0xFFF8FAFC),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "กดปุ่มด้านล่างเพื่อวาง Widget บนหน้าจอโฮมได้ทันที หรือกดรีเฟรชเพื่ออัปเดตข้อมูลล่าสุด",
            color = Color(0xFF94A3B8),
            fontSize = 14.sp
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onPinWidget,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF10B981),
                contentColor = Color(0xFF062018)
            )
        ) {
            Text("วาง Widget บนหน้าจอโฮม", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onRefreshNow,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("รีเฟรชข้อมูลหุ้นตอนนี้", color = Color(0xFFF8FAFC), fontSize = 14.sp)
        }
        Spacer(Modifier.height(12.dp))
        if (backgroundAllowed) {
            Text(
                text = "✓ อนุญาตอัปเดตเบื้องหลังแล้ว",
                color = Color(0xFF10B981),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = onOpenAppSettings,
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("ตั้งค่าแอปเพิ่มเติม (สำหรับ OPPO)", color = Color(0xFF94A3B8), fontSize = 13.sp)
            }
        } else {
            Button(
                onClick = onAllowBackground,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFF59E0B),
                    contentColor = Color(0xFF1F1300)
                )
            ) {
                Text("อนุญาตให้อัปเดตราคาเบื้องหลัง", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "🔔 แจ้งเตือนหุ้นทะลุแนวต้าน",
                    color = Color(0xFFF8FAFC),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "เมื่อราคาปิดเหนือราคาสูงสุด 20 วันก่อนหน้า (ตัวละครั้งต่อวัน)",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )
            }
            Switch(
                checked = alertsOn,
                onCheckedChange = onToggleAlerts,
                colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF10B981))
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "💰 แจ้งเตือนปันผลเกิน 5%",
                    color = Color(0xFFF8FAFC),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "เมื่ออัตราปันผลย้อนหลัง 12 เดือนขึ้นถึง 5% (แจ้งอีกครั้งเมื่อหลุดแล้วกลับมาเกิน)",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )
            }
            Switch(
                checked = dividendAlertsOn,
                onCheckedChange = onToggleDividendAlerts,
                colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF38BDF8))
            )
        }
        TextButton(onClick = onTestAlert) {
            Text("ส่งแจ้งเตือนทดสอบ", color = Color(0xFF38BDF8), fontSize = 13.sp)
        }
        if (status.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text(text = status, color = Color(0xFF94A3B8), fontSize = 13.sp)
        }
        Spacer(Modifier.height(24.dp))
        Text(text = "เวอร์ชัน $version", color = Color(0xFF475569), fontSize = 12.sp)
    }
}
