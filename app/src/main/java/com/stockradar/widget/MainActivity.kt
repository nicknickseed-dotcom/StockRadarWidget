package com.stockradar.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        StockSyncWorker.schedulePeriodic(this)

        setContent {
            SetupScreen(
                status = status.value,
                version = appVersion(),
                onPinWidget = { pinWidgetToHome() },
                onRefreshNow = { refreshInForeground() }
            )
        }
        refreshInForeground()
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
        if (status.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text(text = status, color = Color(0xFF94A3B8), fontSize = 13.sp)
        }
        Spacer(Modifier.height(24.dp))
        Text(text = "เวอร์ชัน $version", color = Color(0xFF475569), fontSize = 12.sp)
    }
}
