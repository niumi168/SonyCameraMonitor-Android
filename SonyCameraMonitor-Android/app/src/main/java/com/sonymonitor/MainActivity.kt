package com.sonymonitor

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonymonitor.model.CameraSettings
import com.sonymonitor.service.CameraDiscoveryService
import com.sonymonitor.vm.CameraViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: CameraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SonyMonitorTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                CameraMonitorApp(state, viewModel)
            }
        }
    }
}

@Composable
fun SonyMonitorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(),
        content = content
    )
}

@Composable
fun CameraMonitorApp(
    state: com.sonymonitor.vm.CameraState,
    viewModel: CameraViewModel
) {
    if (!state.isConnected) {
        ConnectionScreen(viewModel)
    } else {
        MonitorScreen(state, viewModel)
    }
}

// ===== 连接界面 =====
@Composable
fun ConnectionScreen(viewModel: CameraViewModel) {
    var isSearching by remember { mutableStateOf(false) }
    val cameras = remember { mutableStateListOf<com.sonymonitor.model.CameraInfo>() }
    var ipInput by remember { mutableStateOf("") }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("索尼相机监视器", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(32.dp))

            // 搜索按钮
            Button(
                onClick = {
                    isSearching = true
                    cameras.clear()
                    CameraDiscoveryService.searchCameras(
                        onFound = { cameras.add(it) },
                        onComplete = { isSearching = false }
                    )
                },
                enabled = !isSearching
            ) {
                Text(if (isSearching) "搜索中..." else "搜索相机")
            }

            Spacer(Modifier.height(16.dp))

            // 搜索结果
            cameras.forEach { cam ->
                Card(
                    modifier = Modifier.fillMaxWidth(0.8f).padding(4.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.DarkGray)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(cam.modelName, color = Color.White, fontSize = 16.sp)
                        Text(cam.ipAddress, color = Color.Gray, fontSize = 12.sp)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { viewModel.connectToCamera(cam.ipAddress) {}) {
                            Text("连接")
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Divider(color = Color.DarkGray, thickness = 1.dp, modifier = Modifier.fillMaxWidth(0.8f))
            Spacer(Modifier.height(16.dp))

            // 手动输入 IP
            Text("手动输入 IP", color = Color.Gray, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = ipInput,
                    onValueChange = { ipInput = it },
                    label = { Text("相机 IP 地址") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.Gray
                    ),
                    modifier = Modifier.width(200.dp)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    if (ipInput.isNotBlank()) {
                        viewModel.connectToCamera(ipInput) {}
                    }
                }) {
                    Text("连接")
                }
            }
        }
    }
}

// ===== 监视器主界面 =====
@Composable
fun MonitorScreen(
    state: com.sonymonitor.vm.CameraState,
    viewModel: CameraViewModel
) {
    var showControls by remember { mutableStateOf(true) }
    var showTools by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // Live View
        state.liveViewBitmap?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Live View",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } ?: run {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White)
                Spacer(Modifier.height(16.dp))
                Text("正在连接取景器...", color = Color.White)
            }
        }

        // 叠加层
        if (state.showZebra) ZebraOverlay(state)
        if (state.showPeaking) FocusPeakingOverlay(state)
        if (state.showGrid) GridOverlay()
        if (state.showLevel) LevelIndicator(state)
        if (state.showFalseColor) FalseColorOverlay(state)

        // 顶部状态栏
        TopStatusBar(state, viewModel, showControls, { showControls = !showControls })

        // 控制面板
        if (showControls) {
            ControlsPanel(state, viewModel, { showTools = !showTools })
        }

        // 工具面板
        if (showTools) {
            ToolsPanel(state, viewModel) { showTools = false }
        }

        // 直方图/波形
        if (state.showHistogram) {
            HistogramView(state, Modifier.align(Alignment.BottomStart).padding(8.dp))
        }
        if (state.showWaveform) {
            WaveformView(state, Modifier.align(Alignment.BottomEnd).padding(8.dp))
        }
    }
}

// ===== 顶部状态栏 =====
@Composable
fun TopStatusBar(
    state: com.sonymonitor.vm.CameraState,
    viewModel: CameraViewModel,
    showControls: Boolean,
    onToggleControls: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.6f)).padding(8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 电池
        Text(
            "电池: ${state.cameraStatus.batteryLevel}",
            color = Color.Green,
            fontSize = 12.sp
        )

        // 曝光参数
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(state.cameraStatus.fNumber, color = Color.White, fontSize = 12.sp)
            Text(state.cameraStatus.shutterSpeed, color = Color.White, fontSize = 12.sp)
            Text(state.cameraStatus.iso, color = Color.White, fontSize = 12.sp)
        }

        // 断开连接
        TextButton(onClick = { viewModel.disconnect() }) {
            Text("断开", color = Color.Red, fontSize = 12.sp)
        }
    }
}

// ===== 控制面板 =====
@Composable
fun ControlsPanel(
    state: com.sonymonitor.vm.CameraState,
    viewModel: CameraViewModel,
    onToggleTools: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxHeight().width(250.dp)
            .background(Color.Black.copy(alpha = 0.8f)).padding(8.dp)
            .align(Alignment.CenterEnd),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Spacer(Modifier.weight(1f))

        // 拍摄模式
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("still", "movie", "interval").forEach { mode ->
                Button(
                    onClick = { viewModel.setShootMode(mode) },
                    colors = if (state.cameraStatus.shootMode == mode)
                        ButtonDefaults.buttonColors(containerColor = Color.Blue)
                        else ButtonDefaults.buttonColors()
                ) {
                    Text(mode, fontSize = 10.sp)
                }
            }
        }

        // 拍照
        Button(
            onClick = { viewModel.takePhoto() },
            colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("拍照", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }

        // 对焦模式
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("AF", "MF", "DMF").forEach { mode ->
                Button(
                    onClick = { viewModel.setFocusMode(mode) },
                    colors = if (state.cameraStatus.focusMode == mode)
                        ButtonDefaults.buttonColors(containerColor = Color.Blue)
                        else ButtonDefaults.buttonColors()
                ) {
                    Text(mode, fontSize = 10.sp)
                }
            }
        }

        // 工具按钮
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ToolButtonWithCheck("Zebra", state.showZebra) { viewModel.toggleZebra() }
            ToolButtonWithCheck("Peaking", state.showPeaking) { viewModel.togglePeaking() }
            ToolButtonWithCheck("Hist", state.showHistogram) { viewModel.toggleHistogram() }
            ToolButtonWithCheck("Grid", state.showGrid) { viewModel.toggleGrid() }
        }

        Spacer(Modifier.height(8.dp))
        Button(onClick = onToggleTools, modifier = Modifier.fillMaxWidth()) {
            Text("高级设置", fontSize = 12.sp)
        }
    }
}

@Composable
fun ToolButtonWithCheck(label: String, checked: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = if (checked)
            ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
            else ButtonDefaults.buttonColors()
    ) {
        Text(label, fontSize = 10.sp)
    }
}

// ===== 工具/设置面板 =====
@Composable
fun ToolsPanel(
    state: com.sonymonitor.vm.CameraState,
    viewModel: CameraViewModel,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.9f)).padding(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("高级设置", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = onClose) {
                Text("✕", color = Color.White, fontSize = 18.sp)
            }
        }

        Spacer(Modifier.height(16.dp))

        // 光圈
        Text("光圈 (F)", color = Color.White, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("2.8", "4.0", "5.6", "8.0", "11.0", "16.0").forEach { f ->
                Button(onClick = { viewModel.setFNumber(f) },
                    modifier = Modifier.size(56.dp)) {
                    Text("F$f", fontSize = 10.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // 快门
        Text("快门速度", color = Color.White, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("1/1000", "1/500", "1/250", "1/125", "1/60", "1/30", "1/15").forEach { s ->
                Button(onClick = { viewModel.setShutterSpeed(s) },
                    modifier = Modifier.size(72.dp, 40.dp)) {
                    Text(s, fontSize = 9.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // ISO
        Text("ISO", color = Color.White, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("100", "200", "400", "800", "1600", "3200", "6400").forEach { iso ->
                Button(onClick = { viewModel.setIso("ISO$iso") },
                    modifier = Modifier.size(64.dp, 40.dp)) {
                    Text("ISO$iso", fontSize = 9.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // 曝光补偿
        Text("曝光补偿 (EV)", color = Color.White, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("-2.0", "-1.0", "0.0", "+1.0", "+2.0").forEach { ev ->
                Button(onClick = { viewModel.setExposureCompensation(ev) },
                    modifier = Modifier.size(64.dp, 40.dp)) {
                    Text(ev, fontSize = 10.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // 白平衡
        Text("白平衡", color = Color.White, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Daylight", "Shade", "Cloudy", "Incandescent", "Fluorescent").forEach { wb ->
                Button(onClick = { viewModel.setWhiteBalance(wb) },
                    modifier = Modifier.size(88.dp, 40.dp)) {
                    Text(wb.take(3), fontSize = 9.sp)
                }
            }
        }
    }
}