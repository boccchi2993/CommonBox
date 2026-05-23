package com.guanhua.wupinguanli

import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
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
import com.guanhua.wupinguanli.viewmodel.AppViewModelFactory
import com.guanhua.wupinguanli.viewmodel.ConfigViewModel
import com.guanhua.wupinguanli.viewmodel.HomeViewModel
import com.guanhua.wupinguanli.viewmodel.PlaceViewModel
import com.guanhua.wupinguanli.viewmodel.PlacesViewModel
import com.guanhua.wupinguanli.viewmodel.SettingsViewModel
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    companion object {
        private const val URI_SCHEME = "commonbox"
        private const val URI_HOST = "place"
        private val SLUG_REGEX = Regex("^[a-z0-9_-]{1,64}$")
    }

    private lateinit var dataStore: SettingsDataStore
    private var nfcAdapter: NfcAdapter? = null
    private val _nfcSlug = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        dataStore = SettingsDataStore(this)
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)

        if (nfcAdapter == null) {
            Toast.makeText(this, "此设备不支持 NFC", Toast.LENGTH_LONG).show()
        }

        // 冷启动时处理 NFC intent
        handleNfcIntent(intent)

        setContent {
            val config by dataStore.config.collectAsState(initial = null)
            val navController = rememberNavController()
            val nfcSlug by _nfcSlug.collectAsState()

            val startRoute = if (config != null) "home" else "config"

            // 等待导航就绪且配置加载后跳转到 NFC 位置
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

                adapter.enableForegroundDispatch(
                    this, pendingIntent,
                    arrayOf(ndefFilter),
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
        handleNfcIntent(intent)
    }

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
                    // 优先尝试 URI record
                    val uri = record.toUri()
                    if (uri != null && uri.scheme == URI_SCHEME && uri.host == URI_HOST) {
                        val slug = uri.lastPathSegment
                        if (!slug.isNullOrBlank()) return slug
                    }
                } catch (_: Exception) {}

                // fallback: Text record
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
