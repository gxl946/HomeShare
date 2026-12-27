package io.github.gxl946.homeshare

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kernelsustyleuikit.ui.component.FloatingBottomBar
import com.example.kernelsustyleuikit.ui.component.FloatingBottomBarItem
import com.example.kernelsustyleuikit.ui.theme.HyperOs4Theme
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme

class MainActivity : ComponentActivity() {
    private var selectedTab by mutableIntStateOf(0)
    private var probeState by mutableStateOf(ProbeState.CHECKING)
    private var probeSeq = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HyperOs4Theme {
                AppRoot()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        probeModule()
    }

    private fun probeModule() {
        val seq = ++probeSeq
        probeState = ProbeState.CHECKING
        val token = (System.currentTimeMillis()).toString() + ":" + System.nanoTime()
        Heartbeat.clearProbeAck(this)
        try {
            sendBroadcast(
                Intent(Heartbeat.ACTION_PROBE)
                    .setPackage("android")
                    .putExtra(Heartbeat.EXTRA_TOKEN, token)
                    .putExtra(Heartbeat.EXTRA_VERSION, BuildConfig.VERSION_CODE),
            )
        } catch (_: Throwable) {
        }
        Handler(Looper.getMainLooper()).postDelayed({
            if (seq != probeSeq) return@postDelayed
            probeState = when {
                Heartbeat.isProbeAck(this, token) -> ProbeState.ACTIVE
                Heartbeat.hasBootHeartbeat(this) -> ProbeState.BOOT_ONLY
                else -> ProbeState.INACTIVE
            }
        }, 1500L)
    }

    @Composable
    private fun AppRoot() {
        val surfaceColor = colorScheme.surface
        val backdrop = rememberLayerBackdrop {
            drawRect(surfaceColor)
            drawContent()
        }
        val tabs: List<Pair<String, ImageVector>> = listOf(
            "主页" to PreviewHomeIcon,
            "关于" to PreviewAboutIcon,
        )

        Scaffold(
            topBar = {
                when (selectedTab) {
                    0 -> PageHeader(
                        title = "主页",
                        subtitle = "桌面长按分享",
                        action = {
                            RecheckCapsule(onClick = { probeModule() })
                        },
                    )
                }
            },
            bottomBar = {
                Box(modifier = Modifier.fillMaxWidth()) {
                    FloatingBottomBar(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                            )
                            .padding(
                                bottom = 12.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                            ),
                        selectedIndex = { selectedTab },
                        onSelected = { selectedTab = it },
                        backdrop = backdrop,
                        tabsCount = tabs.size,
                        isBlurEnabled = true,
                    ) {
                        tabs.forEachIndexed { index, (label, icon) ->
                            FloatingBottomBarItem(
                                onClick = { selectedTab = index },
                                modifier = Modifier.defaultMinSize(minWidth = 92.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = colorScheme.onSurface,
                                )
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Visible,
                                )
                            }
                        }
                    }
                }
            },
            contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout)
                .only(WindowInsetsSides.Horizontal),
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop),
                ) {
                    when (selectedTab) {
                        1 -> AboutPage()
                        else -> HomePage(innerPadding, probeState)
                    }
                }
            }
        }
    }
}