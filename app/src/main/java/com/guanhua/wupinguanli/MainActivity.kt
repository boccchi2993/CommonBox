package com.guanhua.wupinguanli

import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.os.Bundle
import android.os.Parcelable
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.guanhua.wupinguanli.data.SettingsDataStore
import com.guanhua.wupinguanli.ui.ConfigScreen
import com.guanhua.wupinguanli.ui.HomeScreen
import com.guanhua.wupinguanli.ui.PlaceScreen
import com.guanhua.wupinguanli.ui.PlacesScreen
import com.guanhua.wupinguanli.ui.SettingsScreen
import com.guanhua.wupinguanli.ui.WriteNfcScreen
import com.guanhua.wupinguanli.viewmodel.AppViewModelFactory
import com.guanhua.wupinguanli.viewmodel.ConfigViewModel
import com.guanhua.wupinguanli.viewmodel.HomeViewModel
import com.guanhua.wupinguanli.viewmodel.PlaceViewModel
import com.guanhua.wupinguanli.viewmodel.PlacesViewModel
import com.guanhua.wupinguanli.viewmodel.SettingsViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException

class MainActivity : ComponentActivity() {

    companion object {
        private const val URI_SCHEME = "commonbox"
        private const val URI_HOST = "place"
        private val SLUG_REGEX = Regex("^[a-z0-9_-]{1,64}$")
        private const val PACKAGE_NAME = "com.guanhua.wupinguanli"
    }

    private lateinit var dataStore: SettingsDataStore
    private var nfcAdapter: NfcAdapter? = null
    private val _nfcSlug = MutableStateFlow<String?>(null)
    private val _pendingWriteSlug = MutableStateFlow<String?>(null)
    private val _writeResult = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        dataStore = SettingsDataStore(this)
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)

        if (nfcAdapter == null) {
            Toast.makeText(this, "此设备不支持 NFC", Toast.LENGTH_LONG).show()
        }

        // 冷启动时处理 NFC intent（不在写模式下才读取）
        if (_pendingWriteSlug.value == null) {
            handleNfcIntent(intent)
        }

        setContent {
            val config by dataStore.config.collectAsState(initial = null)
            val navController = rememberNavController()
            val nfcSlug by _nfcSlug.collectAsState()

            val startRoute = if (config != null) "home" else "config"

            LaunchedEffect(nfcSlug, config) {
                nfcSlug?.let { slug ->
                    if (config != null) {
                        navController.navigate("place/$slug?autoAdd=true") {
                            popUpTo("home")
                        }
                        _nfcSlug.value = null
                    }
                }
            }

            NavHost(
                navController = navController,
                startDestination = startRoute
            ) {
                composable("config") {
                    val vm: ConfigViewModel = viewModel(
                        factory = AppViewModelFactory(application, config)
                    )
                    ConfigScreen(
                        viewModel = vm,
                        onConfigSaved = {
                            navController.navigate("home") {
                                popUpTo("config") { inclusive = true }
                            }
                        }
                    )
                }

                composable("home") {
                    val cfg = config
                    if (cfg != null) {
                        val vm: HomeViewModel = viewModel(
                            factory = AppViewModelFactory(application, cfg)
                        )
                        HomeScreen(
                            viewModel = vm,
                            onNavigateToPlaces = {
                                navController.navigate("places")
                            },
                            onNavigateToPlace = { slug ->
                                navController.navigate("place/$slug?autoAdd=true") {
                                    popUpTo("home")
                                }
                            },
                            onNavigateToSettings = {
                                navController.navigate("settings")
                            }
                        )
                    }
                }

                composable("places") {
                    val cfg = config
                    if (cfg != null) {
                        val vm: PlacesViewModel = viewModel(
                            factory = AppViewModelFactory(application, cfg)
                        )
                        PlacesScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onPlaceClick = { slug ->
                                navController.navigate("place/$slug?autoAdd=false") {
                                    popUpTo("home")
                                }
                            },
                            onWriteNfc = { slug ->
                                navController.navigate("write-nfc/$slug")
                            }
                        )
                    }
                }

                composable("settings") {
                    val cfg = config
                    if (cfg != null) {
                        val vm: SettingsViewModel = viewModel(
                            factory = AppViewModelFactory(application, cfg)
                        )
                        SettingsScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onConfigCleared = {
                                navController.navigate("config") {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        )
                    }
                }

                composable(
                    route = "place/{slug}?autoAdd={autoAdd}",
                    arguments = listOf(
                        navArgument("slug") { type = NavType.StringType },
                        navArgument("autoAdd") { type = NavType.BoolType; defaultValue = false }
                    )
                ) { backStackEntry ->
                    val slug = backStackEntry.arguments?.getString("slug") ?: return@composable
                    val autoAdd = backStackEntry.arguments?.getBoolean("autoAdd") ?: false
                    val cfg = config
                    if (cfg != null) {
                        val vm: PlaceViewModel = viewModel(
                            key = slug,
                            factory = AppViewModelFactory(application, cfg)
                        )
                        PlaceScreen(
                            placeSlug = slug,
                            autoAdd = autoAdd,
                            viewModel = vm,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                composable(
                    route = "write-nfc/{slug}",
                    arguments = listOf(navArgument("slug") { type = NavType.StringType })
                ) { backStackEntry ->
                    val slug = backStackEntry.arguments?.getString("slug") ?: return@composable
                    val writeResult by _writeResult.collectAsState()
                    WriteNfcScreen(
                        slug = slug,
                        writeResult = writeResult,
                        onBack = { navController.popBackStack() },
                        onEnterWriteMode = {
                            _pendingWriteSlug.value = slug
                            _writeResult.value = null
                        },
                        onExitWriteMode = {
                            _pendingWriteSlug.value = null
                            _writeResult.value = null
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        nfcAdapter?.let { adapter ->
            if (adapter.isEnabled) {
                val intent = Intent(this, javaClass).apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                val pendingIntent = android.app.PendingIntent.getActivity(
                    this, 0, intent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                )

                val ndefFilter = android.content.IntentFilter(NfcAdapter.ACTION_NDEF_DISCOVERED).apply {
                    try { addDataScheme(URI_SCHEME) }
                    catch (_: android.content.IntentFilter.MalformedMimeTypeException) {}
                }

                val techFilter = if (_pendingWriteSlug.value != null) {
                    android.content.IntentFilter(NfcAdapter.ACTION_TECH_DISCOVERED)
                } else null

                adapter.enableForegroundDispatch(
                    this, pendingIntent,
                    listOfNotNull(ndefFilter, techFilter).toTypedArray(),
                    null
                )
            }
        }
    }

    override fun onPause() {
        super.onPause()
        nfcAdapter?.disableForegroundDispatch(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val writeSlug = _pendingWriteSlug.value
        if (writeSlug != null) {
            handleWriteIntent(intent, writeSlug)
        } else {
            handleNfcIntent(intent)
        }
    }

    // ── WRITE MODE ────────────────────────────────────────

    private fun handleWriteIntent(intent: Intent, slug: String) {
        val tag: Tag? = intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
        if (tag == null) {
            _writeResult.value = "错误: 未检测到 NFC 标签"
            return
        }

        val ndef = Ndef.get(tag)
        if (ndef != null) {
            writeToNdef(ndef, slug)
            return
        }

        val formatable = NdefFormatable.get(tag)
        if (formatable != null) {
            formatToNdef(formatable, slug)
            return
        }

        _writeResult.value = "标签不支持 NDEF\n无法写入"
    }

    private fun writeToNdef(ndef: Ndef, slug: String) {
        try {
            if (!ndef.isWritable) {
                _writeResult.value = "标签不可写\n该标签已锁定为只读"
                return
            }

            val message = buildNdefMessage(slug)
            val requiredSize = message.toByteArray().size
            if (ndef.maxSize < requiredSize) {
                _writeResult.value = "容量不足\n标签容量: ${ndef.maxSize} bytes\n需要: $requiredSize bytes"
                return
            }

            ndef.connect()
            ndef.writeNdefMessage(message)
            ndef.close()
            _writeResult.value = "写入成功"
            Toast.makeText(this, "标签写入成功", Toast.LENGTH_SHORT).show()
        } catch (e: IOException) {
            try { ndef.close() } catch (_: Exception) {}
            _writeResult.value = "写入失败\n${e.message}"
        } catch (e: Exception) {
            try { ndef.close() } catch (_: Exception) {}
            _writeResult.value = "写入失败\n${e.message}"
        }
    }

    private fun formatToNdef(formatable: NdefFormatable, slug: String) {
        try {
            val message = buildNdefMessage(slug)
            formatable.connect()
            formatable.format(message)
            formatable.close()
            _writeResult.value = "写入成功"
            Toast.makeText(this, "标签格式化并写入成功", Toast.LENGTH_SHORT).show()
        } catch (e: IOException) {
            try { formatable.close() } catch (_: Exception) {}
            _writeResult.value = "格式化失败\n${e.message}"
        } catch (e: Exception) {
            try { formatable.close() } catch (_: Exception) {}
            _writeResult.value = "格式化失败\n${e.message}"
        }
    }

    private fun buildNdefMessage(slug: String): NdefMessage {
        val uriRecord = NdefRecord.createUri("$URI_SCHEME://$URI_HOST/$slug")
        val aarRecord = NdefRecord.createApplicationRecord(PACKAGE_NAME)
        return NdefMessage(arrayOf(uriRecord, aarRecord))
    }

    // ── READ MODE ─────────────────────────────────────────

    private fun handleNfcIntent(intent: Intent) {
        val placeSlug = when (intent.action) {
            NfcAdapter.ACTION_NDEF_DISCOVERED -> {
                intent.data?.let { uri ->
                    if (uri.scheme == URI_SCHEME && uri.host == URI_HOST) uri.lastPathSegment
                    else null
                } ?: readPlaceSlugFromNdef(intent)
            }
            Intent.ACTION_VIEW -> {
                intent.data?.let { uri ->
                    if (uri.scheme == URI_SCHEME && uri.host == URI_HOST) uri.lastPathSegment
                    else null
                }
            }
            else -> null
        }

        if (!placeSlug.isNullOrBlank() && isValidSlug(placeSlug)) {
            _nfcSlug.value = placeSlug
        }
    }

    private fun isValidSlug(slug: String): Boolean = slug.matches(SLUG_REGEX)

    private fun readPlaceSlugFromNdef(intent: Intent): String? {
        val rawMessages: Array<Parcelable>? =
            intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
        if (rawMessages == null || rawMessages.isEmpty()) return null

        for (message in rawMessages.map { it as NdefMessage }) {
            for (record in message.records) {
                try {
                    val uri = record.toUri()
                    if (uri != null && uri.scheme == URI_SCHEME && uri.host == URI_HOST) {
                        val slug = uri.lastPathSegment
                        if (!slug.isNullOrBlank()) return slug
                    }
                } catch (_: Exception) {}

                val payload = record.payload
                if (payload.size < 2) continue
                try {
                    val langLen = payload[0].toInt() and 0x3F
                    val text = String(payload, 1 + langLen, payload.size - 1 - langLen)
                    if (text.startsWith("$URI_SCHEME://$URI_HOST/")) {
                        return text.removePrefix("$URI_SCHEME://$URI_HOST/")
                    }
                } catch (_: Exception) { continue }
            }
        }
        return null
    }
}
