package io.github.gxl946.homeshare

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

enum class ProbeState {
    CHECKING,
    ACTIVE,
    BOOT_ONLY,
    INACTIVE,
}

@Composable
fun HomePage(
    innerPadding: PaddingValues,
    probeState: ProbeState,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
    ) {
        Spacer(Modifier.height(innerPadding.calculateTopPadding() + 8.dp))
        ModuleStatusCard(probeState)

        SectionLabel("使用方法")
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
            ) {
                StepRow(1, "在 LSPosed 中启用本模块，作用域勾选「系统框架」和「桌面」，然后重启手机。")
                StepRow(2, "在桌面长按任意应用图标，点击菜单顶栏的分享图标。")
                StepRow(3, "选择分享目标，即可发送这份 APK；带拆分包的应用会自动打包为 .apks。")
            }
        }

        SectionLabel("说明")
        NoteCard(
            title = "工作原理",
            body = "澎湃 4 新桌面是 Flutter/Rust 实现。本模块对桌面的分享按钮做原生指令补丁，" +
                "并在系统框架中接管分享调用，再由模块自己的分享页把 APK 交给系统分享面板。",
        )

        Spacer(Modifier.height(innerPadding.calculateBottomPadding() + 140.dp))
    }
}

@Composable
private fun ModuleStatusCard(state: ProbeState) {
    val active = state == ProbeState.ACTIVE || state == ProbeState.BOOT_ONLY
    val checking = state == ProbeState.CHECKING
    val green = Color(0xFF28B85C)
    val warning = Color(0xFFC2410C)
    val cardBg = when {
        active -> Color(0xFFDDF6E4)
        checking -> Color(0xFFF0F2F6)
        else -> Color(0xFFFDEEE8)
    }
    val labelColor = when {
        active -> Color(0xFF506557)
        checking -> Color(0xFF5B6472)
        else -> Color(0xFF7A4B3A)
    }
    val titleColor = when {
        active -> green
        checking -> Color(0xFF394150)
        else -> warning
    }
    val badgeBg = when {
        active -> Color(0xFFC7EDD3)
        checking -> Color(0xFFE3E7EF)
        else -> Color(0xFFF7D6C8)
    }
    val badgeColor = when {
        active -> Color(0xFF2E8B53)
        checking -> Color(0xFF4B5563)
        else -> Color(0xFF9A3412)
    }
    val bodyColor = when {
        active -> Color(0xFF13261A)
        checking -> Color(0xFF2B3440)
        else -> Color(0xFF4A2618)
    }
    val title = when (state) {
        ProbeState.ACTIVE -> "已激活"
        ProbeState.BOOT_ONLY -> "已加载"
        ProbeState.CHECKING -> "检测中"
        ProbeState.INACTIVE -> "未激活"
    }
    val body = when (state) {
        ProbeState.ACTIVE -> "系统框架已加载本模块"
        ProbeState.BOOT_ONLY -> "心跳正常，未收到实时探测响应"
        ProbeState.CHECKING -> "正在检测系统框架是否已加载本模块…"
        ProbeState.INACTIVE -> "请在 LSPosed 启用本模块、勾选「系统框架」和「桌面」后重启手机"
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(cardBg, RoundedCornerShape(24.dp))
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "模块状态",
                        fontSize = 14.sp,
                        color = labelColor,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "LSPosed · API 102",
                        fontSize = 11.sp,
                        color = badgeColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .background(badgeBg, RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = title,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = body,
                    fontSize = 15.5.sp,
                    color = bodyColor,
                )
            }
            Spacer(Modifier.width(8.dp))
            when (state) {
                ProbeState.ACTIVE, ProbeState.BOOT_ONLY -> CheckCircleBadge()
                ProbeState.CHECKING -> CheckingCircleBadge()
                ProbeState.INACTIVE -> InactiveCircleBadge()
            }
        }
    }
}

@Composable
private fun CheckingCircleBadge() {
    val color = Color(0xFF7C8796)
    Canvas(modifier = Modifier.size(88.dp)) {
        val strokeWidth = 7.dp.toPx()
        val radius = (size.minDimension - strokeWidth) / 2f
        drawCircle(
            color = color,
            radius = radius,
            center = Offset(size.width / 2f, size.height / 2f),
            style = Stroke(width = strokeWidth),
        )
        val dotRadius = 4.dp.toPx()
        drawCircle(color, dotRadius, Offset(size.width * 0.34f, size.height * 0.5f))
        drawCircle(color, dotRadius, Offset(size.width * 0.5f, size.height * 0.5f))
        drawCircle(color, dotRadius, Offset(size.width * 0.66f, size.height * 0.5f))
    }
}

@Composable
private fun InactiveCircleBadge() {
    val color = Color(0xFFE2643B)
    Canvas(modifier = Modifier.size(88.dp)) {
        val strokeWidth = 7.dp.toPx()
        val radius = (size.minDimension - strokeWidth) / 2f
        drawCircle(
            color = color,
            radius = radius,
            center = Offset(size.width / 2f, size.height / 2f),
            style = Stroke(width = strokeWidth),
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.35f, size.height * 0.35f),
            end = Offset(size.width * 0.65f, size.height * 0.65f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.65f, size.height * 0.35f),
            end = Offset(size.width * 0.35f, size.height * 0.65f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun CheckCircleBadge() {
    val green = Color(0xFF34C56A)
    Canvas(modifier = Modifier.size(88.dp)) {
        val strokeWidth = 7.dp.toPx()
        val radius = (size.minDimension - strokeWidth) / 2f
        drawCircle(
            color = green,
            radius = radius,
            center = Offset(size.width / 2f, size.height / 2f),
            style = Stroke(width = strokeWidth),
        )
        val check = Path().apply {
            moveTo(size.width * 0.28f, size.height * 0.52f)
            lineTo(size.width * 0.44f, size.height * 0.67f)
            lineTo(size.width * 0.73f, size.height * 0.35f)
        }
        drawPath(
            path = check,
            color = green,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}