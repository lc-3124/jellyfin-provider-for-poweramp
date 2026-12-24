// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.StrictMode
import android.provider.DocumentsContract
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.ishan.jellyfin_saf.db.AppDatabase
import me.ishan.jellyfin_saf.ui.theme.AppAlertDialog
import me.ishan.jellyfin_saf.ui.theme.AppPalette
import me.ishan.jellyfin_saf.ui.theme.AppTexture
import me.ishan.jellyfin_saf.ui.theme.LocalAppPalette
import me.ishan.jellyfin_saf.ui.theme.LocalAppTexture
import me.ishan.jellyfin_saf.ui.theme.AppTexturePreview
import me.ishan.jellyfin_saf.ui.theme.AppearanceKeys
import me.ishan.jellyfin_saf.ui.theme.JellyfinSaf
import me.ishan.jellyfin_saf.ui.theme.appCornerShape
import me.ishan.jellyfin_saf.ui.theme.appRaisedSurface
import me.ishan.jellyfin_saf.ui.theme.appWellSurface
import me.ishan.jellyfin_saf.ui.theme.embossSecondaryFill
import me.ishan.jellyfin_saf.ui.theme.embossSelectionContent
import me.ishan.jellyfin_saf.ui.theme.embossSelectionFill
import me.ishan.jellyfin_saf.ui.theme.appCardSurface
import me.ishan.jellyfin_saf.ui.theme.appStatusSurface
import me.ishan.jellyfin_saf.ui.theme.appSurfaceShadow
import me.ishan.jellyfin_saf.ui.theme.resolvePalette
import me.ishan.jellyfin_saf.ui.theme.resolveTexture

class MainActivity : ComponentActivity() {
	override fun onCreate(savedInstanceState: Bundle?) {
		// TODO: remove later ?
		StrictMode.setVmPolicy(
			StrictMode.VmPolicy.Builder().detectLeakedClosableObjects().penaltyLog()
				.penaltyDropBox().build()
		)
		
		super.onCreate(savedInstanceState)
		
		enableEdgeToEdge()
		setContent {
			val uiPrefs = remember { getSharedPreferences("ui", Context.MODE_PRIVATE) }
			val systemDark = isSystemInDarkTheme()
			var palette by remember {
				mutableStateOf(
					resolvePalette(
						storedPalette = uiPrefs.getString(AppearanceKeys.PALETTE, null),
						legacyStyle = uiPrefs.getString(AppearanceKeys.LEGACY_STYLE, null),
						systemDark = systemDark
					)
				)
			}
			var texture by remember {
				val storedTexture = uiPrefs.getString(AppearanceKeys.TEXTURE, null)
				if (storedTexture == AppearanceKeys.LEGACY_TEXTURE_GLASS ||
					storedTexture == AppearanceKeys.LEGACY_TEXTURE_MIST
				) {
					// 旧版「玻璃」迁移为「浮雕」，「雾面」迁移为「纸感」并落盘。
					val migrated = if (storedTexture == AppearanceKeys.LEGACY_TEXTURE_GLASS) {
						AppTexture.EMBOSS
					} else {
						AppTexture.PAPER
					}
					uiPrefs.edit()
						.putString(AppearanceKeys.TEXTURE, migrated.id)
						.apply()
				}
				mutableStateOf(resolveTexture(storedTexture))
			}
			JellyfinSaf(palette = palette, texture = texture) {
				Scaffold(
					modifier = Modifier.fillMaxSize(),
					containerColor = Color.Transparent,
					contentColor = MaterialTheme.colorScheme.onBackground
				) { innerPadding ->
					Box(
						modifier = Modifier
							.fillMaxSize()
							.padding(innerPadding),
						contentAlignment = Alignment.TopCenter
					) {
						JellyfinSettings(
							modifier = Modifier
								.widthIn(max = 560.dp)
								.fillMaxWidth(),
							palette = palette,
							texture = texture,
							onPaletteChange = { selected ->
								palette = selected
								// 写新键，同时保留旧 style 键兼容回退/降级
								uiPrefs.edit()
									.putString(AppearanceKeys.PALETTE, selected.id)
									.putString(AppearanceKeys.LEGACY_STYLE, selected.id)
									.apply()
							},
							onTextureChange = { selected ->
								texture = selected
								uiPrefs.edit()
									.putString(AppearanceKeys.TEXTURE, selected.id)
									.apply()
							}
						)
					}
				}
			}
		}
	}
}

@SuppressLint("DefaultLocale")
@Composable
fun JellyfinSettings(
	modifier: Modifier = Modifier,
	palette: AppPalette = AppPalette.LIGHT_BLUE,
	texture: AppTexture = AppTexture.FLAT,
	onPaletteChange: (AppPalette) -> Unit = {},
	onTextureChange: (AppTexture) -> Unit = {}
) {
	val context = LocalContext.current
	val manager = remember { JellyfinClientManager(context) }
	val playbackManager = remember { TrackPlaybackManagerSingleton.getInstance(context) }
	val uiPrefs = remember { context.getSharedPreferences("ui", Context.MODE_PRIVATE) }
	var language by remember {
		mutableStateOf(AppLanguage.fromId(uiPrefs.getString("language", null)))
	}
	val t = remember(language) { AppLanguage.strings(language) }
	val isEmboss = texture == AppTexture.EMBOSS
	var showInfo by remember { mutableStateOf(false) }
	val scope = rememberCoroutineScope()
	
	var url by remember { mutableStateOf(manager.getUrl()) }
	var username by remember { mutableStateOf(manager.getUsername()) }
	var password by remember { mutableStateOf(manager.getPassword()) }
	var maxCacheSize by remember { mutableStateOf(manager.getMaxCacheSize().toString()) }
	var isLoading by remember { mutableStateOf(false) }
	var isAuthenticated by remember { mutableStateOf(manager.isAuthenticated()) }
	var cacheBreakdown by remember { mutableStateOf<TrackPlaybackManager.CacheSizeBreakdown?>(null) }
	var isEvicting by remember { mutableStateOf(false) }
	var isCompleting by remember { mutableStateOf(false) }
	var completeProgress by remember { mutableStateOf("") }
	var isSyncing by remember { mutableStateOf(false) }
	var syncProgress by remember { mutableStateOf("") }
	var showScanDialog by remember { mutableStateOf(false) }
	var showSyncDialog by remember { mutableStateOf(false) }
	var isTestingLatency by remember { mutableStateOf(false) }
	var latencyMs by remember { mutableStateOf<Long?>(null) }
	var latencyFailed by remember { mutableStateOf(false) }
	var isPlanningPush by remember { mutableStateOf(false) }
	var pendingPush by remember { mutableStateOf<PowerampSync.PushPlan?>(null) }
	var favouriteCount by remember { mutableStateOf(0) }
	var quality by remember { mutableStateOf(manager.getQuality()) }
	var showPickerSwap by remember { mutableStateOf(false) }
	var showDeleteDialog by remember { mutableStateOf(false) }
	var showResetConfirm by remember { mutableStateOf(false) }
	var pendingQualityDelete by remember { mutableStateOf<AudioQuality?>(null) }
	var isDeletingQuality by remember { mutableStateOf(false) }
	var isScanning by remember { mutableStateOf(false) }
	var scanProgress by remember { mutableStateOf("") }
	var showCachePackageDialog by remember { mutableStateOf(false) }
	var cachePkgBusy by remember { mutableStateOf(false) }
	var cachePkgProgress by remember { mutableStateOf("") }
	var cachePkgResult by remember { mutableStateOf<String?>(null) }
	var cachePkgCancelFlag by remember { mutableStateOf(false) }
	var statsState by remember {
		mutableStateOf(LibraryStatsState(lastSuccess = manager.loadLastLibraryStats()))
	}
	var statsRefreshNonce by remember { mutableStateOf(0) }
	val requestStatsRefresh: () -> Unit = {
		if (!statsState.loading) statsRefreshNonce++
	}
	
	val cachePackageManager = remember {
		CachePackageManager(context.applicationContext, playbackManager)
	}
	
	// 导入后的刷新：让 SAF 视图和统计立即看到恢复的缓存
	val refreshAfterCachePackageImport: suspend () -> Unit = {
		LocalLibrary.invalidate()
		context.contentResolver.notifyChange(
			DocumentsContract.buildRootsUri(
				context.applicationContext.getString(R.string.documents_authority)
			), null
		)
		val breakdown = withContext(Dispatchers.IO) { playbackManager.getCacheSizeBreakdown() }
		val favourites = withContext(Dispatchers.IO) {
			AppDatabase.getDatabase(context).trackDao().getFavouriteCount()
		}
		withContext(Dispatchers.Main) {
			cacheBreakdown = breakdown
			favouriteCount = favourites
			statsRefreshNonce++
		}
	}
	
	// 仅当目标机还没配置服务器时才应用包内设置，避免覆盖现有设备配置
	val applyImportedCacheSettings: (CachePackageSettings?) -> Unit = { settings ->
		val unconfigured = manager.getUrl().isBlank() && manager.getUsername().isBlank()
		if (settings != null && unconfigured) {
			val restoredUrl = settings.serverUrl?.trim().orEmpty()
			val restoredUser = settings.username?.trim().orEmpty()
			if (restoredUrl.isNotBlank() || restoredUser.isNotBlank()) {
				manager.restoreServerProfile(restoredUrl, restoredUser)
				url = manager.getUrl()
				username = manager.getUsername()
				password = ""
			}
			settings.quality?.let { stored ->
				AudioQuality.entries.firstOrNull { it.name == stored }?.let { restored ->
					quality = restored
					manager.setQuality(restored)
				}
			}
			settings.maxCacheSizeMB?.takeIf { it > 0L }?.let { size ->
				maxCacheSize = size.toString()
				manager.setMaxCacheSize(size)
				playbackManager.setMaxCacheSizeMB(size)
			}
			settings.language?.let { id ->
				language = AppLanguage.fromId(id)
				uiPrefs.edit().putString("language", id).apply()
			}
			settings.palette?.let { id ->
				AppPalette.fromId(id)?.let { onPaletteChange(it) }
			}
			settings.texture?.let { id ->
				AppTexture.fromId(id)?.let { onTextureChange(it) }
			}
		}
	}
	
	val startCachePackageExport: (Uri?) -> Unit = { uri ->
		if (uri != null) {
			showCachePackageDialog = true
			cachePkgBusy = true
			cachePkgResult = null
			cachePkgCancelFlag = false
			cachePkgProgress = t.preparing
			scope.launch {
				try {
					val settings = CachePackageSettings(
						serverUrl = manager.getUrl().ifBlank { null },
						username = manager.getUsername().ifBlank { null },
						quality = manager.getQuality().name,
						maxCacheSizeMB = manager.getMaxCacheSize(),
						language = uiPrefs.getString("language", null),
						palette = uiPrefs.getString(AppearanceKeys.PALETTE, null)
							?: uiPrefs.getString(AppearanceKeys.LEGACY_STYLE, null),
						texture = uiPrefs.getString(AppearanceKeys.TEXTURE, null)
					)
					val result = withContext(Dispatchers.IO) {
						cachePackageManager.exportTo(
							uri = uri,
							settings = settings,
							onProgress = { done, total, bytes ->
								scope.launch(Dispatchers.Main) {
									cachePkgProgress = t.cachePackageExporting(
										done, total, formatFreedBytes(bytes)
									)
								}
							},
							isCancelled = { cachePkgCancelFlag }
						)
					}
					withContext(Dispatchers.Main) {
						cachePkgBusy = false
						cachePkgProgress = ""
						cachePkgResult = t.cachePackageExportDone(
							result.tracks, formatFreedBytes(result.bytes)
						)
					}
				} catch (_: CachePackageZip.CancelledException) {
					withContext(Dispatchers.Main) {
						cachePkgBusy = false
						cachePkgProgress = ""
						cachePkgResult = t.cachePackageCancelled
					}
				} catch (_: CachePackageZip.EmptyCacheException) {
					withContext(Dispatchers.Main) {
						cachePkgBusy = false
						cachePkgProgress = ""
						cachePkgResult = t.cachePackageEmpty
					}
				} catch (e: Exception) {
					withContext(Dispatchers.Main) {
						cachePkgBusy = false
						cachePkgProgress = ""
						cachePkgResult = t.cachePackageFailed(
							e.message ?: e.javaClass.simpleName
						)
					}
				}
			}
		}
	}
	
	val startCachePackageImport: (Uri?) -> Unit = { uri ->
		if (uri != null) {
			showCachePackageDialog = true
			cachePkgBusy = true
			cachePkgResult = null
			cachePkgCancelFlag = false
			cachePkgProgress = t.preparing
			scope.launch {
				var importedStats: CachePackageZip.ImportStats? = null
				var cancelled = false
				var errorMessage: String? = null
				var settingsToApply: CachePackageSettings? = null
				try {
					val result = withContext(Dispatchers.IO) {
						cachePackageManager.importFrom(
							uri = uri,
							onProgress = { done, total ->
								scope.launch(Dispatchers.Main) {
									cachePkgProgress = t.cachePackageImporting(done, total)
								}
							},
							isCancelled = { cachePkgCancelFlag },
							onSettings = { settingsToApply = it }
						)
					}
					importedStats = result.stats
				} catch (_: CachePackageZip.CancelledException) {
					cancelled = true
				} catch (e: Exception) {
					errorMessage = e.message ?: e.javaClass.simpleName
				}
				withContext(Dispatchers.Main) {
					applyImportedCacheSettings(settingsToApply)
					refreshAfterCachePackageImport()
					// 设置可能刚把界面语言切回来，结果用切换后的语言显示
					val strings = AppLanguage.strings(language)
					val stats = importedStats
					cachePkgBusy = false
					cachePkgProgress = ""
					cachePkgResult = when {
						stats != null -> strings.cachePackageImportDone(
							stats.imported, stats.skipped, stats.failed
						)
						cancelled -> strings.cachePackageCancelled
						else -> strings.cachePackageFailed(errorMessage ?: "")
					}
				}
			}
		}
	}
	
	val exportCachePackageLauncher = rememberLauncherForActivityResult(
		ActivityResultContracts.CreateDocument("application/zip")
	) { uri -> startCachePackageExport(uri) }
	val importCachePackageLauncher = rememberLauncherForActivityResult(
		ActivityResultContracts.OpenDocument()
	) { uri -> startCachePackageImport(uri) }
	val cachePackageDefaultName: () -> String = {
		"jellyfin-cache-" +
			SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".zip"
	}
	
	val performScan: (JellyfinClientManager.ScanMode) -> Unit = { mode ->
		isScanning = true
		scanProgress = t.scanStarting
		scope.launch {
			try {
				val result = manager.syncLibrary(
					mode = mode,
					shouldContinue = { isScanning },
					onProgress = { done, total ->
						withContext(Dispatchers.Main) {
							scanProgress = t.scanProgress(done, total)
						}
					}
				)
				withContext(Dispatchers.Main) {
					scanProgress = if (result.full) {
						t.scanComplete(result.albums, result.tracks)
					} else {
						t.scanIncremental(result.tracks)
					}
					Toast.makeText(context, scanProgress, Toast.LENGTH_LONG).show()
					isScanning = false
					statsRefreshNonce++
				}
				
				val breakdown = withContext(Dispatchers.IO) {
					playbackManager.getCacheSizeBreakdown()
				}
				withContext(Dispatchers.Main) {
					cacheBreakdown = breakdown
				}
			} catch (e: Exception) {
				withContext(Dispatchers.Main) {
					scanProgress = t.scanFailed(e.message ?: "")
					Toast.makeText(context, scanProgress, Toast.LENGTH_LONG).show()
					isScanning = false
				}
			}
		}
	}
	
	// 拉取：Jellyfin 收藏 → Poweramp（增量、只增不减、不下载）
	val startPull: () -> Unit = {
		isSyncing = true
		syncProgress = t.readingJellyfin
		scope.launch {
			val result = withContext(Dispatchers.IO) {
				PowerampSync.pullRemoteFavourites(context, manager)
			}
			isSyncing = false
			val message = when {
				result.needsPermission -> t.grantAccess
				result.error != null -> t.syncFailed(result.error ?: "")
				result.written > 0 -> t.pushedToPoweramp(result.written)
				else -> t.pullUpToDate
			}
			Toast.makeText(context, message, Toast.LENGTH_LONG).show()
		}
	}
	
	// 推送第一步：只算计划，弹确认框
	val startPush: () -> Unit = {
		isPlanningPush = true
		syncProgress = t.readingPoweramp
		scope.launch {
			val plan = withContext(Dispatchers.IO) { PowerampSync.planPush(context, manager) }
			isPlanningPush = false
			if (plan == null) {
				Toast.makeText(context, t.grantAccess, Toast.LENGTH_LONG).show()
			} else {
				pendingPush = plan
			}
		}
	}
	
	// 推送第二步：用户确认后才增减 Jellyfin 收藏，然后下载收藏曲目
	val runPush: (PowerampSync.PushPlan) -> Unit = { plan ->
		isSyncing = true
		syncProgress = t.syncing
		scope.launch {
			val result = withContext(Dispatchers.IO) {
				PowerampSync.applyPush(context, manager, plan)
			}
			if (result.error != null) {
				isSyncing = false
				Toast.makeText(
					context, t.syncFailed(result.error ?: ""), Toast.LENGTH_LONG
				).show()
			} else {
				// 只改名单，不触发任何下载；缓存由用户自己决定何时补
				val favourites = withContext(Dispatchers.IO) {
					AppDatabase.getDatabase(context).trackDao().getFavouriteCount()
				}
				favouriteCount = favourites
				isSyncing = false
				Toast.makeText(
					context,
					t.pushDone(result.added, result.removed),
					Toast.LENGTH_LONG
				).show()
			}
		}
	}
	
	val refreshStats: () -> Unit = {
		scope.launch(Dispatchers.IO) {
			val breakdown = playbackManager.getCacheSizeBreakdown()
			val favourites = AppDatabase.getDatabase(context).trackDao().getFavouriteCount()
			withContext(Dispatchers.Main) {
				cacheBreakdown = breakdown
				favouriteCount = favourites
				Toast.makeText(context, t.statsRefreshed, Toast.LENGTH_SHORT).show()
			}
		}
	}
	
	LaunchedEffect(Unit) {
		scope.launch(Dispatchers.IO) {
			val breakdown = playbackManager.getCacheSizeBreakdown()
			val favourites = AppDatabase.getDatabase(context).trackDao().getFavouriteCount()
			withContext(Dispatchers.Main) {
				cacheBreakdown = breakdown
				favouriteCount = favourites
			}
		}
	}
	
	val lifecycleOwner = LocalLifecycleOwner.current
	val statsStateRef = rememberUpdatedState(statsState)
	val isAuthenticatedRef = rememberUpdatedState(isAuthenticated)
	
	LaunchedEffect(isAuthenticated, statsRefreshNonce) {
		if (!isAuthenticated) {
			statsState = LibraryStatsState()
			return@LaunchedEffect
		}
		statsState = statsState.beginLoad(System.currentTimeMillis())
		val result = manager.getLibraryStats()
		val local = if (result is LibraryStatsResult.Failure && statsState.lastSuccess == null) {
			manager.getLocalLibraryStats()
		} else {
			null
		}
		statsState = statsState.applyResult(result, local, System.currentTimeMillis())
	}
	
	DisposableEffect(lifecycleOwner) {
		val observer = LifecycleEventObserver { _, event ->
			if (event == Lifecycle.Event.ON_RESUME) {
				val state = statsStateRef.value
				if (isAuthenticatedRef.value &&
					!state.loading &&
					shouldAutoRefresh(state, System.currentTimeMillis())
				) {
					statsRefreshNonce++
				}
			}
		}
		lifecycleOwner.lifecycle.addObserver(observer)
		onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
	}
	
	Column(
		modifier = modifier
			.fillMaxSize()
			.padding(horizontal = 16.dp, vertical = 8.dp)
			.verticalScroll(rememberScrollState()),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.Top
	) {
		Row(
			modifier = Modifier
				.fillMaxWidth()
				.padding(top = 2.dp, bottom = 2.dp),
			verticalAlignment = Alignment.CenterVertically
		) {
			FitTitle(
				text = t.brand,
				modifier = Modifier
					.weight(1f)
					.padding(end = 8.dp)
			)
			IconButton(
				onClick = { showInfo = true },
				modifier = Modifier
					.size(48.dp)
					.then(
						if (isEmboss) {
							Modifier.appRaisedSurface(
								fill = MaterialTheme.colorScheme.surfaceVariant,
								cornerRadius = 48.dp
							)
						} else {
							Modifier
						}
					)
			) {
				Icon(
					imageVector = Icons.Filled.Info,
					contentDescription = t.about,
					tint = MaterialTheme.colorScheme.primary
				)
			}
		}
		
		if (isAuthenticated) {
			val statusScrimTop = if (palette.isDark) 0.32f else 0.42f
			val statusScrimBottom = if (palette.isDark) 0.44f else 0.52f
			val statusTextShadow = if (isEmboss) {
				Shadow(Color.Black.copy(alpha = 0.32f), Offset(0f, 1.5f), 5f)
			} else {
				null
			}
			val statusBgModifier = if (isEmboss) {
				Modifier.appWellSurface(
					cornerRadius = 24.dp,
					fillBrush = Brush.linearGradient(palette.gradient)
				)
			} else {
				Modifier
					.background(Brush.linearGradient(palette.gradient))
					.background(
						Brush.verticalGradient(
							listOf(
								Color.Black.copy(alpha = statusScrimTop),
								Color.Black.copy(alpha = statusScrimBottom)
							)
						)
					)
					.appStatusSurface(cornerRadius = 24.dp)
			}
			val doLogout: () -> Unit = {
				scope.launch {
					manager.logout()
					// 不在 SharedPreferences 里留明文密码
					manager.clearStoredPassword()
					password = ""
					latencyMs = null
					latencyFailed = false
					statsState = LibraryStatsState()
					statsRefreshNonce = 0
					isAuthenticated = false
				}
			}
			val doSpeedTest: () -> Unit = {
				isTestingLatency = true
				latencyFailed = false
				scope.launch {
					val ms = manager.measureLatency()
					isTestingLatency = false
					latencyMs = ms
					latencyFailed = ms == null
					Toast.makeText(
						context,
						if (ms == null) t.offline else t.latencyToast(ms),
						Toast.LENGTH_SHORT
					).show()
				}
			}
			Card(
				modifier = Modifier
					.fillMaxWidth()
					.appSurfaceShadow(cornerRadius = 24.dp),
				shape = appCornerShape(24.dp),
				colors = CardDefaults.cardColors(containerColor = Color.Transparent)
			) {
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.then(statusBgModifier)
						.padding(horizontal = 16.dp, vertical = 12.dp)
				) {
					Row(verticalAlignment = Alignment.Top) {
						Column(modifier = Modifier.weight(1f)) {
							Text(
								text = "✓ " + t.connected,
								style = MaterialTheme.typography.titleLarge.copy(shadow = statusTextShadow),
								fontWeight = FontWeight.SemiBold,
								color = Color.White
							)
							Text(
								text = "${t.user}: ${manager.getUsername()}",
								style = MaterialTheme.typography.bodyMedium.copy(shadow = statusTextShadow),
								color = Color.White,
								modifier = Modifier.padding(top = 4.dp)
							)
							Text(
								text = manager.getUrl(),
								style = MaterialTheme.typography.bodySmall.copy(shadow = statusTextShadow),
								color = Color.White
							)
						}
						Column(horizontalAlignment = Alignment.End) {
							if (isEmboss) {
								EmbossPillButton(
									text = t.logout,
									onClick = doLogout,
									primary = false
								)
								Spacer(modifier = Modifier.height(8.dp))
								EmbossPillButton(
									text = t.speedTest,
									onClick = doSpeedTest,
									enabled = !isTestingLatency,
									loading = isTestingLatency,
									primary = true
								)
							} else {
								TextButton(
									onClick = doLogout,
									contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
								) {
									Text(
										text = t.logout,
										style = MaterialTheme.typography.labelLarge,
										color = Color.White
									)
								}
								OutlinedButton(
									onClick = doSpeedTest,
									enabled = !isTestingLatency,
									contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
									border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
									colors = ButtonDefaults.outlinedButtonColors(
										contentColor = Color.White
									)
								) {
									if (isTestingLatency) {
										CircularProgressIndicator(
											modifier = Modifier.size(12.dp),
											strokeWidth = 2.dp,
											color = Color.White
										)
									} else {
										Text(t.speedTest, style = MaterialTheme.typography.labelMedium)
									}
								}
							}
						}
					}
				}
			}
		} else {
			LoginField(
				value = url,
				onValueChange = { url = it },
				label = t.urlLabel,
				placeholder = "https://jellyfin.example.com",
				isEmboss = isEmboss
			)
			
			Spacer(modifier = Modifier.height(6.dp))
			
			LoginField(
				value = username,
				onValueChange = { username = it },
				label = t.usernameLabel,
				isEmboss = isEmboss
			)
			
			Spacer(modifier = Modifier.height(6.dp))
			
			LoginField(
				value = password,
				onValueChange = { password = it },
				label = t.passwordLabel,
				password = true,
				isEmboss = isEmboss
			)
			
			Spacer(modifier = Modifier.height(14.dp))
			
			Button(
				onClick = {
					isLoading = true
					manager.updateCredentials(url, username, password)
					
					scope.launch {
						val success = manager.login()
						isLoading = false
						
						if (success) {
							isAuthenticated = true
							
							context.contentResolver.notifyChange(
								DocumentsContract.buildRootsUri(
									context.applicationContext.getString(
										R.string.documents_authority
									)
								), null
							)
							
							Toast.makeText(
								context, t.loginSuccess, Toast.LENGTH_SHORT
							).show()
							
							performScan(JellyfinClientManager.ScanMode.AUTO)
						} else {
							Toast.makeText(
								context, t.loginFailed, Toast.LENGTH_LONG
							).show()
						}
					}
				},
				enabled = !isLoading && url.isNotBlank() && username.isNotBlank(),
				modifier = Modifier
					.fillMaxWidth()
					.then(
						if (isEmboss) {
							val fill = if (!isLoading && url.isNotBlank() && username.isNotBlank()) {
								MaterialTheme.colorScheme.primary
							} else {
								MaterialTheme.colorScheme.surfaceVariant
							}
							Modifier
								.height(50.dp)
								.appRaisedSurface(fill = fill, cornerRadius = 16.dp)
						} else {
							Modifier
						}
					),
				shape = appCornerShape(16.dp),
				elevation = ButtonDefaults.buttonElevation(
					defaultElevation = 0.dp,
					pressedElevation = 0.dp,
					focusedElevation = 0.dp,
					hoveredElevation = 0.dp,
					disabledElevation = 0.dp
				),
				colors = if (isEmboss) {
					ButtonDefaults.buttonColors(
						containerColor = Color.Transparent,
						contentColor = MaterialTheme.colorScheme.onPrimary,
						disabledContainerColor = Color.Transparent,
						disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
					)
				} else {
					ButtonDefaults.buttonColors()
				}
			) {
				if (isLoading) {
					CircularProgressIndicator(
						modifier = Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary
					)
					Spacer(modifier = Modifier.width(8.dp))
					Text(t.connecting)
				} else {
					Text(t.saveLogin)
				}
			}
			
			Spacer(modifier = Modifier.height(6.dp))
			
			OutlinedButton(
				onClick = {
					isLoading = true
					scope.launch {
						val success = manager.testConnection()
						isLoading = false
						
						Toast.makeText(
							context,
							if (success) t.connOk else t.connFail,
							Toast.LENGTH_SHORT
						).show()
					}
				}, enabled = !isLoading && url.isNotBlank(), modifier = Modifier.fillMaxWidth()
			) {
				Text(t.testConnection)
			}
		}
		
		SubtleDivider(modifier = Modifier.padding(vertical = 12.dp))

		SectionLabel(text = t.librarySection)

		if (isAuthenticated) {
			LibraryStatsRow(
				t = t,
				state = statsState,
				onRefresh = requestStatsRefresh,
				onRelogin = {
					scope.launch {
						manager.logout()
						statsState = LibraryStatsState()
						statsRefreshNonce = 0
						isAuthenticated = false
					}
				}
			)
		}
		
		// 扫描入口：点开弹窗选全量 / 增量
		EntryCard(
			title = t.scanLibrary,
			enabled = !isScanning && !isEvicting && isAuthenticated,
			busy = isScanning,
			progress = scanProgress,
			onClick = { showScanDialog = true }
		)
		
		Spacer(modifier = Modifier.height(14.dp))
		
		SectionLabel(text = t.audioCacheSection)
		Text(
			text = t.audioQuality,
			style = MaterialTheme.typography.titleSmall,
			color = MaterialTheme.colorScheme.onSurface,
			modifier = Modifier.align(Alignment.Start)
		)
		Spacer(modifier = Modifier.height(6.dp))
		if (isEmboss) {
			// 浮雕：整条音质轨道下沉，选中的档位浮起来；按下时键帽短暂沉入槽内。
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.appWellSurface(cornerRadius = 26.dp)
					.padding(5.dp),
				horizontalArrangement = Arrangement.spacedBy(5.dp)
			) {
				AudioQuality.entries.reversed().forEach { option ->
					val selected = quality == option
					val label = when (option) {
						AudioQuality.LOSSLESS -> t.lossless
						AudioQuality.MEDIUM -> t.medium
						AudioQuality.LOW -> t.low
					}
					val interaction = remember(option) { MutableInteractionSource() }
					val pressed by interaction.collectIsPressedAsState()
					val surfaceModifier = when {
						selected && pressed -> Modifier.appWellSurface(
							cornerRadius = 20.dp,
							fillColor = embossSelectionFill(palette)
						)
						selected -> Modifier.appRaisedSurface(
							fill = embossSelectionFill(palette),
							cornerRadius = 20.dp
						)
						else -> Modifier
					}
					Box(
						modifier = Modifier
							.weight(1f)
							.height(40.dp)
							.then(surfaceModifier)
							.graphicsLayer {
								if (pressed) {
									scaleX = 0.96f
									scaleY = 0.96f
								}
							}
							.clickable(
								interactionSource = interaction,
								indication = null,
								role = Role.Button,
								onClick = {
									quality = option
									manager.setQuality(option)
								}
							),
						contentAlignment = Alignment.Center
					) {
						Text(
							text = label,
							maxLines = 1,
							style = MaterialTheme.typography.labelLarge,
							fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
							color = if (selected) embossSelectionContent(palette)
							else MaterialTheme.colorScheme.onSurfaceVariant
						)
					}
				}
			}
		} else {
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.spacedBy(8.dp)
			) {
				AudioQuality.entries.reversed().forEach { option ->
					val selected = quality == option
					val label = when (option) {
						AudioQuality.LOSSLESS -> t.lossless
						AudioQuality.MEDIUM -> t.medium
						AudioQuality.LOW -> t.low
					}
					val onClick = {
						quality = option
						manager.setQuality(option)
					}
					if (selected) {
						Button(
							onClick = onClick,
							modifier = Modifier.weight(1f),
							contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
						) {
							Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge)
						}
					} else {
						OutlinedButton(
							onClick = onClick,
							modifier = Modifier.weight(1f),
							contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
						) {
							Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge)
						}
					}
				}
			}
		}
		Text(
			text = when (quality) {
				AudioQuality.LOSSLESS -> t.qualityLossless
				AudioQuality.MEDIUM -> t.qualityMedium
				AudioQuality.LOW -> t.qualityLow
			},
			style = MaterialTheme.typography.bodySmall,
			color = MaterialTheme.colorScheme.onSurfaceVariant,
			modifier = Modifier
				.align(Alignment.Start)
				.padding(top = 4.dp)
		)
		
		Spacer(modifier = Modifier.height(6.dp))
		
		Row(
			modifier = Modifier
				.fillMaxWidth()
				.padding(top = 4.dp),
			verticalAlignment = Alignment.CenterVertically
		) {
			Text(
				text = t.maxCacheSize,
				style = MaterialTheme.typography.bodyMedium,
				modifier = Modifier.weight(1f)
			)
			BasicTextField(
				value = maxCacheSize,
				onValueChange = {
					if (it.isEmpty() || it.all { char -> char.isDigit() }) {
						maxCacheSize = it
						it.toLongOrNull()?.let { size ->
							manager.setMaxCacheSize(size)
							playbackManager.setMaxCacheSizeMB(size)
						}
					}
				},
				singleLine = true,
				textStyle = MaterialTheme.typography.bodyMedium.copy(
					color = MaterialTheme.colorScheme.onSurface
				),
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
				modifier = Modifier
					.width(150.dp)
					.then(
						if (isEmboss) {
							Modifier.appWellSurface(cornerRadius = 12.dp)
						} else {
							Modifier.border(
								1.dp,
								MaterialTheme.colorScheme.outline,
								RoundedCornerShape(10.dp)
							)
						}
					)
					.padding(horizontal = 12.dp, vertical = 9.dp)
			)
		}
		
		Spacer(modifier = Modifier.height(10.dp))
		
		cacheBreakdown?.let { breakdown ->
			CacheStatsTable(
				t = t,
				breakdown = breakdown,
				favouriteCount = favouriteCount,
				onRefresh = refreshStats
			)
		} ?: Text(
			text = t.calculating,
			style = MaterialTheme.typography.bodyMedium,
			color = MaterialTheme.colorScheme.onSurfaceVariant
		)
		
		Spacer(modifier = Modifier.height(6.dp))
		
		// Complete partially downloaded tracks
		val completeEnabled = !isCompleting && !isEvicting && !isSyncing && isAuthenticated
		val completeInteraction = remember { MutableInteractionSource() }
		val completePressed by completeInteraction.collectIsPressedAsState()
		val completeSurface = when {
			!isEmboss -> Modifier
			completeEnabled && completePressed -> Modifier
				.height(48.dp)
				.appWellSurface(
					cornerRadius = 16.dp,
					fillColor = MaterialTheme.colorScheme.primary
				)
			completeEnabled -> Modifier
				.height(48.dp)
				.appRaisedSurface(
					fill = MaterialTheme.colorScheme.primary,
					cornerRadius = 16.dp
				)
			else -> Modifier
				.height(48.dp)
				.clip(appCornerShape(16.dp))
				.background(MaterialTheme.colorScheme.surfaceVariant)
		}
		Button(
			onClick = {
				isCompleting = true
				completeProgress = t.preparing
				scope.launch {
					val result = playbackManager.completePartialTracks(manager) { done, total, title ->
						withContext(Dispatchers.Main) {
							completeProgress = if (total > 0) {
								t.completing(done, total, title)
							} else ""
						}
					}
					val breakdown = withContext(Dispatchers.IO) {
						playbackManager.getCacheSizeBreakdown()
					}
					cacheBreakdown = breakdown
					isCompleting = false
					Toast.makeText(
						context,
						t.completedSummary(result.completed, result.failed, result.skipped),
						Toast.LENGTH_LONG
					).show()
				}
			},
			modifier = Modifier
				.fillMaxWidth()
				.then(completeSurface)
				.graphicsLayer {
					if (isEmboss && completeEnabled && completePressed) {
						scaleX = 0.985f
						scaleY = 0.985f
					}
				},
			enabled = completeEnabled,
			interactionSource = completeInteraction,
			shape = appCornerShape(16.dp),
			elevation = ButtonDefaults.buttonElevation(
				defaultElevation = 0.dp,
				pressedElevation = 0.dp,
				focusedElevation = 0.dp,
				hoveredElevation = 0.dp,
				disabledElevation = 0.dp
			),
			colors = if (isEmboss) {
				ButtonDefaults.buttonColors(
					containerColor = Color.Transparent,
					contentColor = if (completeEnabled) MaterialTheme.colorScheme.onPrimary
					else MaterialTheme.colorScheme.onSurfaceVariant,
					disabledContainerColor = Color.Transparent,
					disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
				)
			} else {
				ButtonDefaults.buttonColors(
					containerColor = MaterialTheme.colorScheme.secondary,
					contentColor = MaterialTheme.colorScheme.onSecondary
				)
			}
		) {
			if (isCompleting) {
				CircularProgressIndicator(
					modifier = Modifier.size(24.dp),
					color = if (isEmboss) MaterialTheme.colorScheme.onPrimary
					else MaterialTheme.colorScheme.onSecondary
				)
				Spacer(modifier = Modifier.width(8.dp))
				Text(
					completeProgress.ifBlank { t.completingShort },
					maxLines = 1
				)
			} else {
				Text(t.completePartial)
			}
		}
		Spacer(modifier = Modifier.height(14.dp))

		// 缓存包：导出 / 导入（登录前也能用来迁移缓存）
		EntryCard(
			title = t.cachePackageEntry,
			enabled = true,
			busy = cachePkgBusy,
			progress = if (cachePkgBusy) cachePkgProgress.ifBlank { t.preparing } else "",
			onClick = { showCachePackageDialog = true }
		)
		Spacer(modifier = Modifier.height(14.dp))

		SectionLabel(text = t.maintenanceSection)

		// 同步点赞：点开弹窗选推送 / 拉取
		EntryCard(
			title = t.syncLikes,
			enabled = !isSyncing && !isPlanningPush && isAuthenticated,
			busy = isSyncing || isPlanningPush,
			progress = syncProgress.ifBlank { t.syncing },
			onClick = { showSyncDialog = true }
		)
		
		Spacer(modifier = Modifier.height(6.dp))
		
		// 破坏性操作：点开弹窗
		EntryCard(
			title = t.delete,
			enabled = !isEvicting && !isDeletingQuality,
			busy = false,
			progress = "",
			danger = true,
			onClick = { showDeleteDialog = true }
		)
	}
	
	if (showScanDialog) {
		AppAlertDialog(
			onDismissRequest = { showScanDialog = false },
			title = { Text(t.scanLibrary) },
			text = {
				Column {
					MenuOption(
						title = t.scanFull,
						subtitle = t.scanFullDesc,
						enabled = !isScanning && !isEvicting && isAuthenticated,
						onClick = {
							showScanDialog = false
							performScan(JellyfinClientManager.ScanMode.FULL)
						}
					)
					HorizontalDivider()
					MenuOption(
						title = t.scanIncrementalOnly,
						subtitle = t.scanIncrementalOnlyDesc,
						enabled = !isScanning && !isEvicting && isAuthenticated,
						onClick = {
							showScanDialog = false
							performScan(JellyfinClientManager.ScanMode.INCREMENTAL)
						}
					)
				}
			},
			confirmButton = {
				TextButton(onClick = { showScanDialog = false }) { Text(t.close) }
			}
		)
	}
	
	if (showSyncDialog) {
		AppAlertDialog(
			onDismissRequest = { showSyncDialog = false },
			title = { Text(t.syncLikes) },
			text = {
				Column {
					MenuOption(
						title = t.push,
						subtitle = t.pushDesc,
						enabled = !isSyncing && !isPlanningPush && isAuthenticated,
						onClick = {
							showSyncDialog = false
							startPush()
						}
					)
					HorizontalDivider()
					MenuOption(
						title = t.pull,
						subtitle = t.pullDesc,
						enabled = !isSyncing && !isPlanningPush && isAuthenticated,
						onClick = {
							showSyncDialog = false
							startPull()
						}
					)
				}
			},
			confirmButton = {
				TextButton(onClick = { showSyncDialog = false }) { Text(t.close) }
			}
		)
	}
	
	if (showCachePackageDialog) {
		AppAlertDialog(
			onDismissRequest = {
				if (!cachePkgBusy) {
					showCachePackageDialog = false
					cachePkgResult = null
				}
			},
			title = { Text(t.cachePackageEntry) },
			text = {
				Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
					when {
						cachePkgBusy -> {
							Row(verticalAlignment = Alignment.CenterVertically) {
								CircularProgressIndicator(
									modifier = Modifier.size(20.dp),
									strokeWidth = 2.dp
								)
								Spacer(modifier = Modifier.width(10.dp))
								Text(
									text = cachePkgProgress.ifBlank { t.preparing },
									style = MaterialTheme.typography.bodyMedium
								)
							}
						}
						cachePkgResult != null -> {
							Text(
								text = cachePkgResult ?: "",
								style = MaterialTheme.typography.bodyMedium
							)
						}
						else -> {
							MenuOption(
								title = t.cachePackageExport,
								subtitle = t.cachePackageExportDesc,
								enabled = !cachePkgBusy,
								onClick = {
									showCachePackageDialog = false
									exportCachePackageLauncher.launch(cachePackageDefaultName())
								}
							)
							HorizontalDivider()
							MenuOption(
								title = t.cachePackageImport,
								subtitle = t.cachePackageImportDesc,
								enabled = !cachePkgBusy,
								onClick = {
									showCachePackageDialog = false
									importCachePackageLauncher.launch(
										arrayOf(
											"application/zip",
											"application/x-zip-compressed",
											"application/octet-stream"
										)
									)
								}
							)
						}
					}
				}
			},
			confirmButton = {
				if (cachePkgBusy) {
					TextButton(
						onClick = { cachePkgCancelFlag = true },
						enabled = !cachePkgCancelFlag
					) { Text(t.cancel) }
				} else {
					TextButton(
						onClick = {
							showCachePackageDialog = false
							cachePkgResult = null
						}
					) { Text(t.close) }
				}
			}
		)
	}
	
	if (showDeleteDialog) {
		AppAlertDialog(
			onDismissRequest = { showDeleteDialog = false },
			title = { Text(t.delete) },
			text = {
				Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
					MenuOption(
						title = t.trim,
						subtitle = t.trimDesc,
						onClick = {
							showDeleteDialog = false
							isEvicting = true
							playbackManager.performEviction { count ->
								isEvicting = false
								scope.launch(Dispatchers.IO) {
									val breakdown = playbackManager.getCacheSizeBreakdown()
									withContext(Dispatchers.Main) {
										cacheBreakdown = breakdown
										Toast.makeText(
											context, t.evicted(count), Toast.LENGTH_SHORT
										).show()
									}
								}
							}
						}
					)
					HorizontalDivider()
					MenuOption(
						title = t.unfinished,
						subtitle = t.unfinishedDesc,
						onClick = {
							showDeleteDialog = false
							scope.launch(Dispatchers.IO) {
								playbackManager.deletePartialFiles(excludeFavourites = true)
								val breakdown = playbackManager.getCacheSizeBreakdown()
								withContext(Dispatchers.Main) {
									cacheBreakdown = breakdown
									Toast.makeText(
										context, t.partialDeleted, Toast.LENGTH_SHORT
									).show()
								}
							}
						}
					)
					HorizontalDivider()
					Column(
						modifier = Modifier
							.fillMaxWidth()
							.padding(top = 10.dp, bottom = 4.dp)
					) {
						Text(
							text = t.deleteByQuality,
							style = MaterialTheme.typography.bodyLarge,
							color = MaterialTheme.colorScheme.onSurface
						)
						Text(
							text = t.deleteQualityDesc,
							style = MaterialTheme.typography.bodySmall,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
							modifier = Modifier.padding(top = 2.dp)
						)
						Row(
							modifier = Modifier
								.fillMaxWidth()
								.padding(top = 8.dp),
							horizontalArrangement = Arrangement.spacedBy(8.dp)
						) {
							listOf(
								AudioQuality.LOSSLESS to t.lossless,
								AudioQuality.MEDIUM to t.quality128k,
								AudioQuality.LOW to t.quality64k
							).forEach { (option, label) ->
								OutlinedButton(
									onClick = {
										showDeleteDialog = false
										pendingQualityDelete = option
									},
									enabled = !isDeletingQuality,
									modifier = Modifier.weight(1f),
									contentPadding = PaddingValues(
										horizontal = 4.dp, vertical = 6.dp
									),
									colors = ButtonDefaults.outlinedButtonColors(
										contentColor = MaterialTheme.colorScheme.error
									)
								) {
									Text(
										text = label,
										maxLines = 1,
										style = MaterialTheme.typography.labelLarge
									)
								}
							}
						}
					}
					HorizontalDivider()
					MenuOption(
						title = t.allTracks,
						subtitle = t.allTracksDesc,
						danger = true,
						onClick = {
							showDeleteDialog = false
							scope.launch(Dispatchers.IO) {
								playbackManager.deleteAllTracks(excludeFavourites = true)
								val breakdown = playbackManager.getCacheSizeBreakdown()
								withContext(Dispatchers.Main) {
									cacheBreakdown = breakdown
									Toast.makeText(
										context, t.allDeleted, Toast.LENGTH_SHORT
									).show()
								}
							}
						}
					)
					HorizontalDivider()
					MenuOption(
						title = t.favouriteTracks,
						subtitle = t.favouriteDesc,
						danger = true,
						onClick = {
							showDeleteDialog = false
							scope.launch(Dispatchers.IO) {
								playbackManager.deleteFavouriteTracks()
								val breakdown = playbackManager.getCacheSizeBreakdown()
								withContext(Dispatchers.Main) {
									cacheBreakdown = breakdown
									Toast.makeText(
										context, t.favDeleted, Toast.LENGTH_SHORT
									).show()
								}
							}
						}
					)
					HorizontalDivider()
					MenuOption(
						title = t.resetAll,
						subtitle = t.resetDesc,
						danger = true,
						onClick = {
							showDeleteDialog = false
							showResetConfirm = true
						}
					)
				}
			},
			confirmButton = {
				TextButton(onClick = { showDeleteDialog = false }) { Text(t.close) }
			}
		)
	}
	
	val qualityPendingDelete = pendingQualityDelete
	if (qualityPendingDelete != null) {
		val qualityLabel = when (qualityPendingDelete) {
			AudioQuality.LOSSLESS -> t.lossless
			AudioQuality.MEDIUM -> t.quality128k
			AudioQuality.LOW -> t.quality64k
		}
		AppAlertDialog(
			onDismissRequest = {
				if (!isDeletingQuality) pendingQualityDelete = null
			},
			title = { Text(t.deleteQualityConfirmTitle(qualityLabel)) },
			text = { Text(t.deleteQualityConfirmBody(qualityLabel)) },
			confirmButton = {
				TextButton(
					enabled = !isDeletingQuality,
					onClick = {
						if (isDeletingQuality) return@TextButton
						val quality = qualityPendingDelete
						isDeletingQuality = true
						pendingQualityDelete = null
						scope.launch(Dispatchers.IO) {
							var result: TrackPlaybackManager.QualityDeleteResult? = null
							var breakdown: TrackPlaybackManager.CacheSizeBreakdown? = null
							try {
								result = playbackManager.deleteTracksByQuality(
									quality = quality,
									excludeFavourites = true
								)
								breakdown = playbackManager.getCacheSizeBreakdown()
							} catch (e: Exception) {
								Log.e("JellyfinSettings", "Quality delete failed", e)
							}
							val deleteResult = result
							val updatedBreakdown = breakdown
							withContext(Dispatchers.Main) {
								if (updatedBreakdown != null) {
									cacheBreakdown = updatedBreakdown
								}
								isDeletingQuality = false
								if (deleteResult != null) {
									Toast.makeText(
										context,
										t.qualityDeleted(
											qualityLabel,
											deleteResult.deletedFiles,
											formatFreedBytes(deleteResult.freedBytes),
											deleteResult.skippedTotal
										),
										Toast.LENGTH_LONG
									).show()
								}
							}
						}
					}
				) {
					Text(t.delete, color = MaterialTheme.colorScheme.error)
				}
			},
			dismissButton = {
				TextButton(
					enabled = !isDeletingQuality,
					onClick = { pendingQualityDelete = null }
				) { Text(t.cancel) }
			}
		)
	}
	
	if (showPickerSwap) {
		PickerSwapDialog(
			t = t,
			onDismiss = { showPickerSwap = false }
		)
	}
	
	if (showInfo) {
		AppInfoDialog(
			t = t,
			language = language,
			palette = palette,
			texture = texture,
			onPaletteChange = onPaletteChange,
			onTextureChange = onTextureChange,
			onLanguageChange = { selected ->
				language = selected
				uiPrefs.edit().putString("language", selected.id).apply()
			},
			onOpenPickerFix = {
				showInfo = false
				showPickerSwap = true
			},
			onDismiss = { showInfo = false }
		)
	}
	
	// 推送确认框：只有点了“推送”并算完计划后才出现
	val plan = pendingPush
	if (plan != null) {
		AppAlertDialog(
			onDismissRequest = { pendingPush = null },
			title = { Text(t.pushConfirmTitle) },
			text = {
				Text(
					if (plan.total == 0) t.pushConfirmNone
					else t.pushConfirmBody(plan.added.size, plan.removed.size)
				)
			},
			confirmButton = {
				TextButton(
					onClick = {
						pendingPush = null
						// 没有变化时这个按钮只是“关闭”，不能顺手触发下载
						if (plan.total > 0) runPush(plan)
					}
				) {
					Text(if (plan.total == 0) t.close else t.push)
				}
			},
			dismissButton = if (plan.total > 0) {
				{
					TextButton(onClick = { pendingPush = null }) { Text(t.cancel) }
				}
			} else null
		)
	}
	
	if (showResetConfirm) {
		AppAlertDialog(
			onDismissRequest = { showResetConfirm = false },
			title = { Text(t.resetTitle) },
			text = {
				Text(t.resetBody)
			},
			confirmButton = {
				TextButton(
					onClick = {
						showResetConfirm = false
						scope.launch(Dispatchers.IO) {
							val db = AppDatabase.getDatabase(context)
							playbackManager.deleteAllTracks(excludeFavourites = false)
							playbackManager.deleteAllAlbumArts()
							db.clearAllTables()
							val breakdown = playbackManager.getCacheSizeBreakdown()
							withContext(Dispatchers.Main) {
								cacheBreakdown = breakdown
								Toast.makeText(
									context, t.resetDone, Toast.LENGTH_SHORT
								).show()
							}
						}
					}
				) {
					Text(t.reset, color = MaterialTheme.colorScheme.error)
				}
			},
			dismissButton = {
				TextButton(onClick = { showResetConfirm = false }) { Text(t.cancel) }
			}
		)
	}
}

/** 标题自动缩放，保证一行显示完整（不省略）。 */
@Composable
private fun FitTitle(text: String, modifier: Modifier = Modifier) {
	val measurer = rememberTextMeasurer()
	BoxWithConstraints(modifier) {
		// 留一点余量，避免和右上角按钮贴住
		val available = (constraints.maxWidth - 24).coerceAtLeast(1)
		val probe = measurer.measure(
			text = AnnotatedString(text),
			style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
		)
		val scale = if (probe.size.width > 0) available.toFloat() / probe.size.width else 1f
		val resolved = (24f * scale * 0.98f).coerceIn(11f, 22f)
		Text(
			text = text,
			fontSize = resolved.sp,
			fontWeight = FontWeight.SemiBold,
			maxLines = 1,
			softWrap = false,
			color = MaterialTheme.colorScheme.onSurface
		)
	}
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
	Text(
		text = text,
		style = MaterialTheme.typography.labelLarge,
		fontWeight = FontWeight.SemiBold,
		color = MaterialTheme.colorScheme.primary,
		modifier = modifier
			.fillMaxWidth()
			.padding(top = 2.dp, bottom = 6.dp)
	)
}

@Composable
private fun SubtleDivider(modifier: Modifier = Modifier) {
	HorizontalDivider(
		modifier = modifier,
		thickness = 1.dp,
		color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
	)
}

@Composable
private fun EntryCard(
	title: String,
	enabled: Boolean = true,
	busy: Boolean = false,
	progress: String = "",
	danger: Boolean = false,
	onClick: () -> Unit
) {
	val contentAlpha = if (enabled || busy) 1f else 0.45f
	val emboss = LocalAppTexture.current == AppTexture.EMBOSS
	val interaction = remember { MutableInteractionSource() }
	val pressed by interaction.collectIsPressedAsState()
	val cardSurface = if (emboss && enabled && pressed) {
		Modifier.appWellSurface(cornerRadius = 16.dp)
	} else {
		Modifier.appCardSurface(cornerRadius = 16.dp)
	}
	Card(
		modifier = Modifier
			.fillMaxWidth()
			.then(cardSurface),
		shape = appCornerShape(16.dp),
		colors = CardDefaults.cardColors(
			containerColor = Color.Transparent,
			contentColor = MaterialTheme.colorScheme.onSurface
		),
		elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
	) {
		Column(modifier = Modifier.animateContentSize()) {
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.clickable(
						interactionSource = interaction,
						indication = if (emboss) null else LocalIndication.current,
						enabled = enabled,
						role = Role.Button,
						onClick = onClick
					)
					.padding(horizontal = 16.dp, vertical = 9.dp)
					.alpha(contentAlpha),
				verticalAlignment = Alignment.CenterVertically
			) {
				Text(
					text = title,
					style = MaterialTheme.typography.titleMedium,
					fontWeight = FontWeight.SemiBold,
					color = if (danger) MaterialTheme.colorScheme.error
					else MaterialTheme.colorScheme.onSurface
				)
				Spacer(modifier = Modifier.weight(1f))
				if (busy) {
					CircularProgressIndicator(
						modifier = Modifier.size(18.dp),
						strokeWidth = 2.dp
					)
				} else {
					val arrowModifier = if (emboss) {
						Modifier
							.size(30.dp)
							.appRaisedSurface(
								fill = MaterialTheme.colorScheme.surfaceVariant,
								cornerRadius = 50.dp
							)
					} else {
						Modifier
					}
					Box(modifier = arrowModifier, contentAlignment = Alignment.Center) {
						Icon(
							imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
							contentDescription = null,
							tint = MaterialTheme.colorScheme.onSurfaceVariant,
							modifier = Modifier.size(if (emboss) 18.dp else 20.dp)
						)
					}
				}
			}
			AnimatedVisibility(visible = busy && progress.isNotBlank()) {
				Text(
					text = progress,
					style = MaterialTheme.typography.bodySmall,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
					maxLines = 2,
					modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 9.dp)
				)
			}
		}
	}
}

@Composable
private fun MenuOption(
	title: String,
	subtitle: String? = null,
	danger: Boolean = false,
	enabled: Boolean = true,
	onClick: () -> Unit
) {
	Column(
		modifier = Modifier
			.fillMaxWidth()
			.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
			.padding(horizontal = 4.dp, vertical = 12.dp)
			.alpha(if (enabled) 1f else 0.55f)
	) {
		Text(
			text = title,
			style = MaterialTheme.typography.bodyLarge,
			color = when {
				!enabled -> MaterialTheme.colorScheme.onSurfaceVariant
				danger -> MaterialTheme.colorScheme.error
				else -> MaterialTheme.colorScheme.onSurface
			}
		)
		subtitle?.let {
			Text(
				text = it,
				style = MaterialTheme.typography.bodySmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant
			)
		}
	}
}

@Composable
private fun LoginField(
	value: String,
	onValueChange: (String) -> Unit,
	label: String,
	placeholder: String? = null,
	password: Boolean = false,
	isEmboss: Boolean
) {
	val transformation = if (password) PasswordVisualTransformation() else VisualTransformation.None
	if (isEmboss) {
		OutlinedTextField(
			value = value,
			onValueChange = onValueChange,
			label = { Text(label) },
			placeholder = placeholder?.let { { Text(it) } },
			modifier = Modifier
				.fillMaxWidth()
				.appWellSurface(cornerRadius = 14.dp),
			shape = appCornerShape(14.dp),
			visualTransformation = transformation,
			singleLine = true,
			colors = OutlinedTextFieldDefaults.colors(
				focusedBorderColor = Color.Transparent,
				unfocusedBorderColor = Color.Transparent,
				disabledBorderColor = Color.Transparent,
				errorBorderColor = Color.Transparent
			)
		)
	} else {
		OutlinedTextField(
			value = value,
			onValueChange = onValueChange,
			label = { Text(label) },
			placeholder = placeholder?.let { { Text(it) } },
			modifier = Modifier.fillMaxWidth(),
			visualTransformation = transformation,
			singleLine = true
		)
	}
}

@Composable
private fun EmbossPillButton(
	text: String,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	loading: Boolean = false,
	primary: Boolean = false
) {
	val scheme = MaterialTheme.colorScheme
	val texture = LocalAppTexture.current
	val emboss = texture == AppTexture.EMBOSS
	val palette = LocalAppPalette.current
	val fill = if (primary) scheme.primary else embossSecondaryFill(palette)
	val contentColor = if (primary) scheme.onPrimary else scheme.onSurface
	val shape = appCornerShape(50.dp)
	val interaction = remember { MutableInteractionSource() }
	val pressed by interaction.collectIsPressedAsState()
	val surfaceModifier = when {
		emboss && enabled && pressed -> Modifier.appWellSurface(
			cornerRadius = 50.dp,
			fillColor = fill
		)
		emboss && enabled -> Modifier.appRaisedSurface(fill = fill, cornerRadius = 50.dp)
		emboss -> Modifier.clip(shape).background(fill)
		else -> Modifier.clip(shape).background(fill, shape)
	}
	Row(
		modifier = modifier
			.heightIn(min = 40.dp)
			.then(surfaceModifier)
			.graphicsLayer {
				if (emboss && pressed && enabled) {
					scaleX = 0.97f
					scaleY = 0.97f
				}
			}
			.clickable(
				interactionSource = interaction,
				indication = if (emboss) null else LocalIndication.current,
				enabled = enabled,
				role = Role.Button,
				onClick = onClick
			)
			.alpha(if (enabled) 1f else 0.45f)
			.padding(horizontal = 14.dp, vertical = 8.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.Center
	) {
		if (loading) {
			CircularProgressIndicator(
				modifier = Modifier.size(14.dp),
				strokeWidth = 2.dp,
				color = contentColor
			)
		} else {
			Text(text, style = MaterialTheme.typography.labelLarge, color = contentColor, maxLines = 1)
		}
	}
}

private fun formatMb(bytes: Long): String =
	String.format("%.1f MB", bytes / (1024.0 * 1024.0))

/** 删除结果反馈用的紧凑字节格式，避免几 MB 显示成 0.00 GiB。 */
private fun formatFreedBytes(bytes: Long): String {
	val kib = 1024.0
	val mib = kib * 1024.0
	val gib = mib * 1024.0
	return when {
		bytes >= gib.toLong() -> String.format("%.2f GiB", bytes / gib)
		bytes >= mib.toLong() -> String.format("%.1f MiB", bytes / mib)
		bytes >= kib.toLong() -> String.format("%.1f KiB", bytes / kib)
		else -> "$bytes B"
	}
}


@Composable
private fun LibraryStatsRow(
	t: UiStrings,
	state: LibraryStatsState,
	onRefresh: () -> Unit,
	onRelogin: () -> Unit
) {
	val display = resolveLibraryStatsDisplay(state)
	val emboss = LocalAppTexture.current == AppTexture.EMBOSS
	Column(
		modifier = Modifier
			.fillMaxWidth()
			.padding(bottom = 8.dp)
	) {
		val serverStats = display.serverStats
		when {
			serverStats != null -> {
				Row(
					modifier = Modifier.fillMaxWidth(),
					verticalAlignment = Alignment.CenterVertically
				) {
					Text(
						text = t.libraryStats(serverStats.albums, serverStats.tracks),
						style = MaterialTheme.typography.bodyMedium,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						modifier = Modifier.weight(1f)
					)
					if (display.loading) {
						CircularProgressIndicator(
							modifier = Modifier.size(14.dp),
							strokeWidth = 2.dp,
							color = MaterialTheme.colorScheme.onSurfaceVariant
						)
					} else {
						IconButton(
							onClick = onRefresh,
							modifier = Modifier
								.size(if (emboss) 36.dp else 28.dp)
								.then(
									if (emboss) {
										Modifier.appRaisedSurface(
											fill = MaterialTheme.colorScheme.surfaceVariant,
											cornerRadius = 50.dp
										)
									} else {
										Modifier
									}
								)
						) {
							Icon(
								imageVector = Icons.Filled.Refresh,
								contentDescription = t.libraryStatsRefresh,
								tint = MaterialTheme.colorScheme.onSurfaceVariant,
								modifier = Modifier.size(if (emboss) 18.dp else 18.dp)
							)
						}
					}
				}
				display.error?.let { error ->
					Row(
						modifier = Modifier.fillMaxWidth(),
						verticalAlignment = Alignment.CenterVertically
					) {
						Text(
							text = t.libraryStatsStale(statsErrorText(t, error)),
							style = MaterialTheme.typography.bodySmall,
							color = MaterialTheme.colorScheme.error,
							modifier = Modifier.weight(1f)
						)
						StatsActionButton(
							label = if (error.isAuthError()) t.relogin else t.retry,
							enabled = !display.loading,
							onClick = if (error.isAuthError()) onRelogin else onRefresh
						)
					}
				}
			}
			
			display.loading -> {
				Text(
					text = t.fetchingStats,
					style = MaterialTheme.typography.bodyMedium,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
					modifier = Modifier.align(Alignment.Start)
				)
			}
			
			else -> {
				val error = display.error
				if (error != null) {
					Row(
						modifier = Modifier.fillMaxWidth(),
						verticalAlignment = Alignment.CenterVertically
					) {
						Text(
							text = t.libraryStatsFailed(statsErrorText(t, error)),
							style = MaterialTheme.typography.bodyMedium,
							color = MaterialTheme.colorScheme.error,
							modifier = Modifier.weight(1f)
						)
						StatsActionButton(
							label = if (error.isAuthError()) t.relogin else t.retry,
							enabled = true,
							onClick = if (error.isAuthError()) onRelogin else onRefresh
						)
					}
				} else {
					Text(
						text = t.fetchingStats,
						style = MaterialTheme.typography.bodyMedium,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						modifier = Modifier.align(Alignment.Start)
					)
				}
				display.localStats?.let { local ->
					Text(
						text = t.localLibraryStats(local.albums, local.tracks),
						style = MaterialTheme.typography.bodySmall,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						modifier = Modifier.padding(top = 2.dp)
					)
				}
			}
		}
	}
}

@Composable
private fun StatsActionButton(label: String, enabled: Boolean, onClick: () -> Unit) {
	TextButton(
		onClick = onClick,
		enabled = enabled,
		contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
	) {
		Text(label, style = MaterialTheme.typography.labelLarge)
	}
}

private fun LibraryStatsError.isAuthError(): Boolean =
	this == LibraryStatsError.UNAUTHORIZED || this == LibraryStatsError.NOT_AUTHENTICATED

private fun statsErrorText(t: UiStrings, error: LibraryStatsError): String = when (error) {
	LibraryStatsError.UNAUTHORIZED, LibraryStatsError.NOT_AUTHENTICATED -> t.statsErrorAuth
	LibraryStatsError.TIMEOUT -> t.statsErrorTimeout
	LibraryStatsError.NETWORK -> t.statsErrorNetwork
	LibraryStatsError.HTTP, LibraryStatsError.INVALID_RESPONSE -> t.statsErrorServer
	LibraryStatsError.UNKNOWN -> t.statsErrorUnknown
}


@Composable
private fun CacheStatsTable(
	t: UiStrings,
	breakdown: TrackPlaybackManager.CacheSizeBreakdown,
	favouriteCount: Int,
	onRefresh: () -> Unit
) {
	val audioBytes = breakdown.partialFilesSize + breakdown.completeFilesSize
	val songs = breakdown.completeSongsNum + breakdown.partialSongsNum
	val numberStyle = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
	val bodyNumberStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
	val emboss = LocalAppTexture.current == AppTexture.EMBOSS
	val interaction = remember { MutableInteractionSource() }
	val pressed by interaction.collectIsPressedAsState()
	val cardSurface = if (emboss && pressed) {
		Modifier.appWellSurface(cornerRadius = 16.dp)
	} else {
		Modifier.appCardSurface(cornerRadius = 16.dp)
	}
	Card(
		modifier = Modifier
			.fillMaxWidth()
			.then(cardSurface)
			.clickable(
				interactionSource = interaction,
				indication = if (emboss) null else LocalIndication.current,
				onClickLabel = t.refreshStats,
				role = Role.Button,
				onClick = onRefresh
			),
		shape = appCornerShape(16.dp),
		colors = CardDefaults.cardColors(
			containerColor = Color.Transparent,
			contentColor = MaterialTheme.colorScheme.onSurface
		),
		elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
	) {
		Column {
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 14.dp, vertical = 9.dp),
				verticalAlignment = Alignment.CenterVertically
			) {
				Text(
					text = t.cachedTotal(formatGib(audioBytes), songs),
					style = numberStyle,
					fontWeight = FontWeight.SemiBold,
					modifier = Modifier.weight(1f)
				)
				val refreshBadge = if (emboss) {
					Modifier
						.size(30.dp)
						.appRaisedSurface(
							fill = MaterialTheme.colorScheme.surfaceVariant,
							cornerRadius = 50.dp
						)
				} else {
					Modifier.size(20.dp)
				}
				Box(modifier = refreshBadge, contentAlignment = Alignment.Center) {
					Icon(
						imageVector = Icons.Filled.Refresh,
						contentDescription = null,
						tint = MaterialTheme.colorScheme.onSurfaceVariant,
						modifier = Modifier.size(if (emboss) 17.dp else 20.dp)
					)
				}
			}
			SubtleDivider()
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.then(
						if (emboss) {
							Modifier
								.padding(horizontal = 10.dp, vertical = 6.dp)
								.appWellSurface(cornerRadius = 14.dp)
						} else {
							Modifier
						}
					)
					.padding(
						horizontal = if (emboss) 6.dp else 8.dp,
						vertical = if (emboss) 8.dp else 7.dp
					)
			) {
				listOf(AudioQuality.LOSSLESS, AudioQuality.MEDIUM, AudioQuality.LOW).forEach { q ->
					Column(
						modifier = Modifier.weight(1f),
						horizontalAlignment = Alignment.CenterHorizontally
					) {
						Text(
							text = (breakdown.qualityCounts[q] ?: 0).toString(),
							style = numberStyle,
							fontWeight = FontWeight.SemiBold,
							color = when (q) {
								AudioQuality.LOSSLESS -> MaterialTheme.colorScheme.primary
								AudioQuality.MEDIUM -> MaterialTheme.colorScheme.secondary
								AudioQuality.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
							}
						)
						Text(
							text = when (q) {
								AudioQuality.LOSSLESS -> t.lossless
								AudioQuality.MEDIUM -> t.medium
								AudioQuality.LOW -> t.low
							},
							style = MaterialTheme.typography.bodySmall,
							color = MaterialTheme.colorScheme.onSurfaceVariant
						)
					}
				}
			}
			SubtleDivider()
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 14.dp, vertical = 7.dp),
				verticalAlignment = Alignment.CenterVertically
			) {
				Row(
					modifier = Modifier.weight(1f),
					verticalAlignment = Alignment.CenterVertically
				) {
					Text(
						text = t.favouritesLabel,
						style = MaterialTheme.typography.bodyMedium
					)
					Spacer(modifier = Modifier.width(6.dp))
					Text(
						text = favouriteCount.toString(),
						style = bodyNumberStyle,
						fontWeight = FontWeight.SemiBold,
						color = MaterialTheme.colorScheme.primary
					)
				}
				Row(verticalAlignment = Alignment.CenterVertically) {
					Text(
						text = t.partialLabel,
						style = MaterialTheme.typography.bodySmall,
						color = MaterialTheme.colorScheme.onSurfaceVariant
					)
					Spacer(modifier = Modifier.width(6.dp))
					Text(
						text = breakdown.partialSongsNum.toString(),
						style = bodyNumberStyle
					)
				}
			}
			SubtleDivider()
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 14.dp, vertical = 7.dp)
			) {
				Text(
					text = "${t.artwork} ${formatMb(breakdown.albumArtsSize)}",
					style = MaterialTheme.typography.bodySmall,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
					modifier = Modifier.weight(1f)
				)
				Text(
					text = "${t.database} ${formatMb(breakdown.databaseSize)}",
					style = MaterialTheme.typography.bodySmall,
					color = MaterialTheme.colorScheme.onSurfaceVariant
				)
			}
		}
	}
}

@Composable
private fun PaletteSwatch(
	palette: AppPalette,
	selected: Boolean,
	label: String,
	modifier: Modifier = Modifier,
	onClick: () -> Unit
) {
	val shape = RoundedCornerShape(12.dp)
	val scheme = palette.colorScheme
	val emboss = LocalAppTexture.current == AppTexture.EMBOSS
	val baseModifier = if (emboss) {
		modifier
			.height(48.dp)
			.appRaisedSurface(fill = scheme.background, cornerRadius = 12.dp)
			.then(
				if (selected) {
					Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, shape)
				} else {
					Modifier
				}
			)
	} else {
		modifier
			.height(48.dp)
			.clip(shape)
			.background(scheme.background)
			.border(
				width = if (selected) 3.dp else 1.dp,
				color = if (selected) MaterialTheme.colorScheme.onSurface
				else MaterialTheme.colorScheme.outline,
				shape = shape
			)
	}
	Box(
		modifier = baseModifier
			.semantics { contentDescription = label }
			.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
			.padding(6.dp)
	) {
		Row(
			modifier = Modifier.fillMaxSize(),
			horizontalArrangement = Arrangement.spacedBy(3.dp)
		) {
			listOf(scheme.primary, scheme.secondary, scheme.tertiary).forEach { color ->
				Box(
					modifier = Modifier
						.weight(1f)
						.fillMaxHeight()
						.clip(RoundedCornerShape(4.dp))
						.background(color)
				)
			}
		}
	}
}

@Composable
private fun AppInfoDialog(
	t: UiStrings,
	language: AppLanguage,
	palette: AppPalette,
	texture: AppTexture,
	onPaletteChange: (AppPalette) -> Unit,
	onTextureChange: (AppTexture) -> Unit,
	onLanguageChange: (AppLanguage) -> Unit,
	onOpenPickerFix: () -> Unit,
	onDismiss: () -> Unit
) {
	val uriHandler = LocalUriHandler.current
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	AppAlertDialog(
		onDismissRequest = onDismiss,
		title = { Text(t.about) },
		text = {
			Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
				// 设置区
				Text(t.language, style = MaterialTheme.typography.titleSmall)
				AppLanguage.entries.forEach { option ->
					Row(
						modifier = Modifier
							.fillMaxWidth()
							.heightIn(min = 48.dp)
							.selectable(
								selected = language == option,
								role = Role.RadioButton,
								onClick = { onLanguageChange(option) }
							)
							.padding(horizontal = 4.dp),
						verticalAlignment = Alignment.CenterVertically
					) {
						RadioButton(
							selected = language == option,
							onClick = null
						)
						Text(
							text = when (option) {
								AppLanguage.AUTO -> t.auto
								AppLanguage.ENGLISH -> t.english
								AppLanguage.CHINESE -> t.chinese
								AppLanguage.JAPANESE -> t.japanese
							},
							modifier = Modifier.padding(start = 4.dp)
						)
					}
				}
				SubtleDivider(modifier = Modifier.padding(vertical = 12.dp))
				Text(t.paletteLabel, style = MaterialTheme.typography.titleSmall)
				Row(
					modifier = Modifier
						.fillMaxWidth()
						.padding(top = 10.dp, bottom = 4.dp),
					horizontalArrangement = Arrangement.spacedBy(8.dp)
				) {
					AppPalette.entries.forEach { option ->
						PaletteSwatch(
							palette = option,
							selected = option == palette,
							label = t.paletteName(option),
							modifier = Modifier.weight(1f),
							onClick = { onPaletteChange(option) }
						)
					}
				}
				SubtleDivider(modifier = Modifier.padding(vertical = 12.dp))
				Text(t.textureLabel, style = MaterialTheme.typography.titleSmall)
				Row(
					modifier = Modifier
						.fillMaxWidth()
						.padding(top = 10.dp, bottom = 4.dp),
					horizontalArrangement = Arrangement.spacedBy(8.dp)
				) {
					AppTexture.entries.forEach { option ->
						val label = t.textureName(option)
						val selected = option == texture
						Column(
							modifier = Modifier
								.weight(1f)
								.clip(RoundedCornerShape(12.dp))
								.selectable(
									selected = selected,
									role = Role.RadioButton,
									onClick = { onTextureChange(option) }
								)
								.padding(horizontal = 2.dp, vertical = 4.dp),
							horizontalAlignment = Alignment.CenterHorizontally
						) {
							AppTexturePreview(
								palette = palette,
								texture = option,
								selected = selected,
								modifier = Modifier
									.fillMaxWidth()
									.height(48.dp)
							)
							Text(
								text = label,
								style = MaterialTheme.typography.labelMedium,
								fontWeight = if (selected) FontWeight.SemiBold
								else FontWeight.Medium,
								color = if (selected) MaterialTheme.colorScheme.primary
								else MaterialTheme.colorScheme.onSurfaceVariant,
								textAlign = TextAlign.Center,
								maxLines = 2,
								overflow = TextOverflow.Ellipsis,
								modifier = Modifier
									.fillMaxWidth()
									.padding(top = 6.dp)
							)
						}
					}
				}
				SubtleDivider(modifier = Modifier.padding(vertical = 12.dp))
				TextButton(
					onClick = {
						scope.launch {
							val path = withContext(Dispatchers.IO) { DiagLog.export(context) }
							Toast.makeText(
								context,
								if (path != null) "${t.exportDiag}: $path" else t.exportFailed,
								Toast.LENGTH_LONG
							).show()
						}
					},
					modifier = Modifier.heightIn(min = 48.dp),
					contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
				) {
					Text(t.exportDiag)
				}
				// 子菜单：文件选择器修复（Shizuku）
				Row(
					modifier = Modifier
						.fillMaxWidth()
						.clip(RoundedCornerShape(8.dp))
						.clickable(
							onClickLabel = t.pickerFixEntry,
							role = Role.Button,
							onClick = onOpenPickerFix
						)
						.heightIn(min = 48.dp)
						.padding(horizontal = 4.dp, vertical = 8.dp),
					verticalAlignment = Alignment.CenterVertically
				) {
					Text(
						text = t.pickerFixEntry,
						style = MaterialTheme.typography.bodyLarge,
						color = MaterialTheme.colorScheme.onSurface,
						modifier = Modifier.weight(1f)
					)
					Icon(
						imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
						contentDescription = null,
						tint = MaterialTheme.colorScheme.onSurfaceVariant
					)
				}
				SubtleDivider(modifier = Modifier.padding(vertical = 12.dp))
				// 归属与许可：协议、上游作者、主作者作为一组放在面板下方
				Column {
					Box(
						modifier = Modifier
							.clip(RoundedCornerShape(6.dp))
							.background(MaterialTheme.colorScheme.secondaryContainer)
							.padding(horizontal = 8.dp, vertical = 3.dp)
					) {
						Text(
							text = "GPL-3.0-only",
							style = MaterialTheme.typography.labelMedium,
							fontWeight = FontWeight.SemiBold,
							color = MaterialTheme.colorScheme.onSecondaryContainer
						)
					}
					Text(
						text = t.licenseSummary,
						style = MaterialTheme.typography.bodySmall,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						modifier = Modifier.padding(top = 6.dp)
					)
				}
				// 上游原作者：缩小后置，不争夺主署名
				Row(
					modifier = Modifier
						.fillMaxWidth()
						.padding(top = 2.dp)
						.clip(RoundedCornerShape(8.dp))
						.clickable(
							onClickLabel = t.openGithub,
							role = Role.Button
						) {
							uriHandler.openUri("https://github.com/ishanjain28/jellyfin-saf-provider")
						}
						.heightIn(min = 48.dp)
						.padding(horizontal = 4.dp),
					verticalAlignment = Alignment.CenterVertically
				) {
					Text(
						text = t.aboutUpstreamAuthor,
						style = MaterialTheme.typography.bodySmall,
						color = MaterialTheme.colorScheme.onSurfaceVariant
					)
				}
				Text(
					text = t.creditsNote,
					style = MaterialTheme.typography.bodySmall,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
					modifier = Modifier.padding(top = 2.dp)
				)
				// 主作者署名固定在最下方
				Spacer(modifier = Modifier.height(10.dp))
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.appCardSurface(cornerRadius = 16.dp, accent = true)
						.clickable(
							onClickLabel = t.openGithub,
							role = Role.Button
						) {
							uriHandler.openUri("https://github.com/lc-3124")
						}
						.padding(horizontal = 16.dp, vertical = 14.dp)
				) {
					Text(
						text = t.aboutAuthor,
						style = MaterialTheme.typography.labelMedium,
						color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
					)
					Row(
						modifier = Modifier
							.fillMaxWidth()
							.padding(top = 2.dp),
						verticalAlignment = Alignment.CenterVertically
					) {
						Text(
							text = "Lc3124",
							style = MaterialTheme.typography.titleLarge,
							fontWeight = FontWeight.SemiBold,
							color = MaterialTheme.colorScheme.onPrimaryContainer,
							modifier = Modifier.weight(1f)
						)
						Text(
							text = "↗",
							style = MaterialTheme.typography.titleMedium,
							color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
						)
					}
					Text(
						text = "github.com/lc-3124",
						style = MaterialTheme.typography.bodySmall,
						color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f),
						modifier = Modifier.padding(top = 2.dp)
					)
				}
			}
		},
		confirmButton = {
			TextButton(onClick = onDismiss) { Text(t.close) }
		}
	)
}
private fun formatGib(bytes: Long): String =
	String.format("%.2f GiB", bytes / (1024.0 * 1024.0 * 1024.0))
