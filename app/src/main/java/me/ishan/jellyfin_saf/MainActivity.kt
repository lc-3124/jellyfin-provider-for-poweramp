// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.os.StrictMode
import android.provider.DocumentsContract
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.ishan.jellyfin_saf.db.AppDatabase
import me.ishan.jellyfin_saf.ui.theme.AppAlertDialog
import me.ishan.jellyfin_saf.ui.theme.AppPalette
import me.ishan.jellyfin_saf.ui.theme.AppTexture
import me.ishan.jellyfin_saf.ui.theme.LocalAppTexture
import me.ishan.jellyfin_saf.ui.theme.AppTexturePreview
import me.ishan.jellyfin_saf.ui.theme.AppearanceKeys
import me.ishan.jellyfin_saf.ui.theme.JellyfinSaf
import me.ishan.jellyfin_saf.ui.theme.appCornerShape
import me.ishan.jellyfin_saf.ui.theme.appPillShape
import me.ishan.jellyfin_saf.ui.theme.appCardSurface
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
				if (storedTexture == AppearanceKeys.LEGACY_TEXTURE_EMBOSS || storedTexture == AppearanceKeys.LEGACY_TEXTURE_MIST) {
					// 旧版「浮雕 / 雾面」自动迁移为「纸感」并落盘，避免反复读取旧值。
					uiPrefs.edit()
						.putString(AppearanceKeys.TEXTURE, AppTexture.PAPER.id)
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
	var statsState by remember {
		mutableStateOf(LibraryStatsState(lastSuccess = manager.loadLastLibraryStats()))
	}
	var statsRefreshNonce by remember { mutableStateOf(0) }
	val requestStatsRefresh: () -> Unit = {
		if (!statsState.loading) statsRefreshNonce++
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
				
				// 扫描完成后重建目录树；收藏同步（拉取/推送）改为手动入口
				val indexed = withContext(Dispatchers.IO) {
					FolderLibrary.rebuild(context)
				}
				val breakdown = withContext(Dispatchers.IO) {
					playbackManager.getCacheSizeBreakdown()
				}
				withContext(Dispatchers.Main) {
					if (indexed > 0) {
						Toast.makeText(
							context, t.foldersIndexed(indexed), Toast.LENGTH_SHORT
						).show()
					}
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
			// 目录树还没建过就补一次（不需要完整扫描）
			if (manager.isAuthenticated() && FolderLibrary.get(context) == null) {
				runCatching { FolderLibrary.rebuild(context) }
			}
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
			.padding(horizontal = 20.dp)
			.padding(top = 10.dp, bottom = 28.dp)
			.verticalScroll(rememberScrollState()),
		horizontalAlignment = Alignment.Start,
		verticalArrangement = Arrangement.Top
	) {
		Row(
			modifier = Modifier
				.fillMaxWidth()
				.padding(bottom = 10.dp),
			verticalAlignment = Alignment.CenterVertically
		) {
			FitTitle(
				text = t.brand,
				modifier = Modifier
					.weight(1f)
					.padding(end = 10.dp)
			)
			IconButton(
				onClick = { showInfo = true },
				modifier = Modifier
					.size(48.dp)
					.clip(appPillShape())
					.background(MaterialTheme.colorScheme.surfaceVariant)
			) {
				Icon(
					imageVector = Icons.Filled.Info,
					contentDescription = t.about,
					tint = MaterialTheme.colorScheme.onSurface
				)
			}
		}
		
		if (isAuthenticated) {
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.appCardSurface(cornerRadius = 24.dp)
					.padding(horizontal = 16.dp, vertical = 16.dp)
			) {
				Row(verticalAlignment = Alignment.CenterVertically) {
					IconBadge(
						icon = Icons.Filled.CheckCircle,
						tint = MaterialTheme.colorScheme.primary,
						size = 44.dp
					)
					Spacer(modifier = Modifier.width(14.dp))
					Column(modifier = Modifier.weight(1f)) {
						Text(
							text = t.connected,
							style = MaterialTheme.typography.titleLarge,
							fontWeight = FontWeight.Bold,
							color = MaterialTheme.colorScheme.onSurface
						)
						Text(
							text = "${t.user}: ${manager.getUsername()}",
							style = MaterialTheme.typography.bodyMedium,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
							maxLines = 1,
							overflow = TextOverflow.Ellipsis,
							modifier = Modifier.padding(top = 2.dp)
						)
						Text(
							text = manager.getUrl(),
							style = MaterialTheme.typography.bodySmall,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
							maxLines = 1,
							overflow = TextOverflow.Ellipsis
						)
					}
				}
				Spacer(modifier = Modifier.height(14.dp))
				Row(
					modifier = Modifier.fillMaxWidth(),
					horizontalArrangement = Arrangement.spacedBy(10.dp)
				) {
					Button(
						onClick = {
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
						},
						enabled = !isTestingLatency,
						shape = appCornerShape(14.dp),
						modifier = Modifier
							.weight(1f)
							.height(44.dp),
						contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
					) {
						if (isTestingLatency) {
							CircularProgressIndicator(
								modifier = Modifier.size(16.dp),
								strokeWidth = 2.dp,
								color = MaterialTheme.colorScheme.onPrimary
							)
						} else {
							Text(t.speedTest, style = MaterialTheme.typography.labelLarge, maxLines = 1)
						}
					}
					Button(
						onClick = {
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
						},
						shape = appCornerShape(14.dp),
						colors = ButtonDefaults.buttonColors(
							containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
							contentColor = MaterialTheme.colorScheme.onSurface
						),
						modifier = Modifier
							.weight(1f)
							.height(44.dp),
						contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
					) {
						Text(t.logout, style = MaterialTheme.typography.labelLarge, maxLines = 1)
					}
				}
			}
		} else {
			val fieldShape = appCornerShape(16.dp)
			OutlinedTextField(
				value = url,
				onValueChange = { url = it },
				label = { Text(t.urlLabel) },
				placeholder = { Text("https://jellyfin.example.com") },
				modifier = Modifier.fillMaxWidth(),
				shape = fieldShape,
				singleLine = true
			)
			Spacer(modifier = Modifier.height(10.dp))
			OutlinedTextField(
				value = username,
				onValueChange = { username = it },
				label = { Text(t.usernameLabel) },
				modifier = Modifier.fillMaxWidth(),
				shape = fieldShape,
				singleLine = true
			)
			Spacer(modifier = Modifier.height(10.dp))
			OutlinedTextField(
				value = password,
				onValueChange = { password = it },
				label = { Text(t.passwordLabel) },
				modifier = Modifier.fillMaxWidth(),
				shape = fieldShape,
				visualTransformation = PasswordVisualTransformation(),
				singleLine = true
			)
			Spacer(modifier = Modifier.height(18.dp))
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
				shape = appCornerShape(16.dp),
				modifier = Modifier
					.fillMaxWidth()
					.height(50.dp)
			) {
				if (isLoading) {
					CircularProgressIndicator(
						modifier = Modifier.size(20.dp),
						strokeWidth = 2.dp,
						color = MaterialTheme.colorScheme.onPrimary
					)
					Spacer(modifier = Modifier.width(8.dp))
					Text(t.connecting)
				} else {
					Text(t.saveLogin)
				}
			}
			Spacer(modifier = Modifier.height(10.dp))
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
				},
				enabled = !isLoading && url.isNotBlank(),
				shape = appCornerShape(16.dp),
				modifier = Modifier
					.fillMaxWidth()
					.height(48.dp)
			) {
				Text(t.testConnection)
			}
		}
		
		Spacer(modifier = Modifier.height(22.dp))
		SectionLabel(text = t.librarySection)
		
		val statsDisplay = resolveLibraryStatsDisplay(statsState)
		if (isAuthenticated && statsDisplay.error != null) {
			StatsNotificationCard(
				t = t,
				display = statsDisplay,
				error = statsDisplay.error,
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
			Spacer(modifier = Modifier.height(10.dp))
		}
		GroupCard {
			if (isAuthenticated && (statsDisplay.serverStats != null || statsDisplay.loading || statsDisplay.error == null)) {
				LibraryStatsRow(
					t = t,
					state = statsState,
					onRefresh = requestStatsRefresh
				)
				SettingsDivider()
			}
			SettingsRow(
				icon = Icons.Filled.Refresh,
				title = t.scanLibrary,
				subtitle = "${t.scanFull} · ${t.scanIncrementalOnly}",
				enabled = !isScanning && !isEvicting && isAuthenticated,
				busy = isScanning,
				progress = scanProgress,
				onClick = { showScanDialog = true }
			)
		}
		
		Spacer(modifier = Modifier.height(24.dp))
		SectionLabel(text = t.audioCacheSection)
		Text(
			text = t.audioQuality,
			style = MaterialTheme.typography.titleSmall,
			color = MaterialTheme.colorScheme.onSurface,
			modifier = Modifier.padding(bottom = 8.dp)
		)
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
				val shape = appPillShape()
				Button(
					onClick = {
						quality = option
						manager.setQuality(option)
					},
					modifier = Modifier
						.weight(1f)
						.height(42.dp)
						.then(
							if (selected) Modifier else Modifier.border(
								1.dp,
								MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
								shape
							)
						),
					shape = shape,
					colors = ButtonDefaults.buttonColors(
						containerColor = if (selected) MaterialTheme.colorScheme.primary
						else MaterialTheme.colorScheme.surfaceVariant,
						contentColor = if (selected) MaterialTheme.colorScheme.onPrimary
						else MaterialTheme.colorScheme.onSurface
					),
					contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
				) {
					Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge)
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
			modifier = Modifier.padding(top = 6.dp)
		)
		
		Spacer(modifier = Modifier.height(14.dp))
		Row(
			modifier = Modifier
				.fillMaxWidth()
				.appCardSurface(cornerRadius = 18.dp)
				.padding(horizontal = 16.dp, vertical = 12.dp),
			verticalAlignment = Alignment.CenterVertically
		) {
			Text(
				text = t.maxCacheSize,
				style = MaterialTheme.typography.bodyMedium,
				fontWeight = FontWeight.SemiBold,
				color = MaterialTheme.colorScheme.onSurface,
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
					color = MaterialTheme.colorScheme.onSurface,
					textAlign = TextAlign.End
				),
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
				modifier = Modifier
					.width(110.dp)
					.border(
						1.dp,
						MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
						appCornerShape(12.dp)
					)
					.padding(horizontal = 12.dp, vertical = 10.dp)
			)
		}
		
		Spacer(modifier = Modifier.height(12.dp))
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
		
		Spacer(modifier = Modifier.height(12.dp))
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
				.height(48.dp),
			shape = appCornerShape(16.dp),
			enabled = !isCompleting && !isEvicting && !isSyncing && isAuthenticated,
			colors = ButtonDefaults.buttonColors(
				containerColor = MaterialTheme.colorScheme.primary,
				contentColor = MaterialTheme.colorScheme.onPrimary
			)
		) {
			if (isCompleting) {
				CircularProgressIndicator(
					modifier = Modifier.size(20.dp),
					strokeWidth = 2.dp,
					color = MaterialTheme.colorScheme.onPrimary
				)
				Spacer(modifier = Modifier.width(8.dp))
				Text(completeProgress.ifBlank { t.completingShort }, maxLines = 1)
			} else {
				Text(t.completePartial)
			}
		}
		
		Spacer(modifier = Modifier.height(24.dp))
		SectionLabel(text = t.maintenanceSection)
		GroupCard {
			SettingsRow(
				icon = Icons.Filled.Star,
				title = t.syncLikes,
				subtitle = t.pushDesc,
				enabled = !isSyncing && !isPlanningPush && isAuthenticated,
				busy = isSyncing || isPlanningPush,
				progress = syncProgress.ifBlank { t.syncing },
				onClick = { showSyncDialog = true }
			)
			SettingsDivider()
			SettingsRow(
				icon = Icons.Filled.Delete,
				title = t.delete,
				danger = true,
				enabled = !isEvicting && !isDeletingQuality,
				onClick = { showDeleteDialog = true }
			)
		}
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
		color = MaterialTheme.colorScheme.onSurfaceVariant,
		modifier = modifier
			.fillMaxWidth()
			.padding(top = 4.dp, bottom = 8.dp)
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
private fun SettingsDivider() {
	val paper = LocalAppTexture.current == AppTexture.PAPER
	HorizontalDivider(
		modifier = Modifier.padding(start = 70.dp, end = 16.dp),
		thickness = 1.dp,
		color = if (paper) {
			MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
		} else {
			MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
		}
	)
}

@Composable
private fun GroupCard(
	modifier: Modifier = Modifier,
	content: @Composable ColumnScope.() -> Unit
) {
	Column(
		modifier = modifier
			.fillMaxWidth()
			.appCardSurface(cornerRadius = 22.dp),
		content = content
	)
}

@Composable
private fun IconBadge(
	icon: ImageVector,
	tint: Color,
	size: androidx.compose.ui.unit.Dp = 40.dp
) {
	val texture = LocalAppTexture.current
	val scheme = MaterialTheme.colorScheme
	val shape = if (texture == AppTexture.PAPER) RoundedCornerShape(8.dp) else CircleShape
	val boxModifier = Modifier
		.size(size)
		.clip(shape)
		.background(
			when (texture) {
				AppTexture.PAPER -> Color.Transparent
				else -> tint.copy(alpha = 0.16f)
			}
		)
		.then(
			when (texture) {
				AppTexture.PAPER -> Modifier.border(
					1.4.dp,
					scheme.onSurface.copy(alpha = 0.72f),
					shape
				)
				AppTexture.GLASS -> Modifier.border(
					1.dp,
					scheme.outline.copy(alpha = 0.38f),
					shape
				)
				else -> Modifier
			}
		)
	Box(modifier = boxModifier, contentAlignment = Alignment.Center) {
		Icon(
			imageVector = icon,
			contentDescription = null,
			tint = if (texture == AppTexture.PAPER) scheme.onSurface else tint,
			modifier = Modifier.size(size * 0.5f)
		)
	}
}

@Composable
private fun SettingsRow(
	icon: ImageVector,
	title: String,
	subtitle: String? = null,
	enabled: Boolean = true,
	busy: Boolean = false,
	progress: String = "",
	danger: Boolean = false,
	onClick: (() -> Unit)? = null,
	trailing: (@Composable () -> Unit)? = null
) {
	val scheme = MaterialTheme.colorScheme
	val contentAlpha = if (enabled || busy) 1f else 0.45f
	val click = onClick
	val rowModifier = Modifier
		.fillMaxWidth()
		.then(
			if (click != null) {
				Modifier.clickable(enabled = enabled, role = Role.Button, onClick = click)
			} else {
				Modifier
			}
		)
		.padding(horizontal = 16.dp, vertical = 14.dp)
		.alpha(contentAlpha)
	Row(modifier = rowModifier, verticalAlignment = Alignment.CenterVertically) {
		IconBadge(icon = icon, tint = if (danger) scheme.error else scheme.primary)
		Spacer(modifier = Modifier.width(14.dp))
		Column(modifier = Modifier.weight(1f)) {
			Text(
				text = title,
				style = MaterialTheme.typography.titleMedium,
				fontWeight = FontWeight.SemiBold,
				color = if (danger) scheme.error else scheme.onSurface,
				maxLines = 2,
				overflow = TextOverflow.Ellipsis
			)
			val sub = if (busy && progress.isNotBlank()) progress else subtitle
			if (!sub.isNullOrBlank()) {
				Text(
					text = sub,
					style = MaterialTheme.typography.bodySmall,
					color = scheme.onSurfaceVariant,
					maxLines = 2,
					overflow = TextOverflow.Ellipsis,
					modifier = Modifier.padding(top = 2.dp)
				)
			}
		}
		if (busy) {
			Spacer(modifier = Modifier.width(8.dp))
			CircularProgressIndicator(
				modifier = Modifier.size(18.dp),
				strokeWidth = 2.dp,
				color = scheme.primary
			)
		} else if (trailing != null) {
			trailing()
		} else if (click != null) {
			Icon(
				imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
				contentDescription = null,
				tint = scheme.onSurfaceVariant,
				modifier = Modifier.size(22.dp)
			)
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
	onRefresh: () -> Unit
) {
	val display = resolveLibraryStatsDisplay(state)
	val server = display.serverStats
	val title = if (server != null) {
		t.libraryStats(server.albums, server.tracks)
	} else {
		t.fetchingStats
	}
	val subtitle = display.localStats?.let { t.localLibraryStats(it.albums, it.tracks) }
	SettingsRow(
		icon = Icons.AutoMirrored.Filled.List,
		title = title,
		subtitle = subtitle,
		trailing = {
			if (display.loading) {
				CircularProgressIndicator(
					modifier = Modifier.size(18.dp),
					strokeWidth = 2.dp,
					color = MaterialTheme.colorScheme.onSurfaceVariant
				)
			} else {
				IconButton(onClick = onRefresh, modifier = Modifier.size(40.dp)) {
					Icon(
						imageVector = Icons.Filled.Refresh,
						contentDescription = t.libraryStatsRefresh,
						tint = MaterialTheme.colorScheme.onSurfaceVariant,
						modifier = Modifier.size(20.dp)
					)
				}
			}
		}
	)
}

@Composable
private fun StatsNotificationCard(
	t: UiStrings,
	display: LibraryStatsDisplay,
	error: LibraryStatsError,
	onRefresh: () -> Unit,
	onRelogin: () -> Unit
) {
	val message = if (display.serverStats != null) {
		t.libraryStatsStale(statsErrorText(t, error))
	} else {
		t.libraryStatsFailed(statsErrorText(t, error))
	}
	val localText = if (display.serverStats == null) {
		display.localStats?.let { t.localLibraryStats(it.albums, it.tracks) }
	} else {
		null
	}
	val isAuth = error.isAuthError()
	Column(
		modifier = Modifier
			.fillMaxWidth()
			.appCardSurface(cornerRadius = 22.dp)
			.padding(horizontal = 16.dp, vertical = 14.dp)
	) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			IconBadge(icon = Icons.Filled.Warning, tint = MaterialTheme.colorScheme.error)
			Spacer(modifier = Modifier.width(12.dp))
			Column(modifier = Modifier.weight(1f)) {
				Text(
					text = message,
					style = MaterialTheme.typography.bodyMedium,
					color = MaterialTheme.colorScheme.onSurface
				)
				if (localText != null) {
					Text(
						text = localText,
						style = MaterialTheme.typography.bodySmall,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						modifier = Modifier.padding(top = 2.dp)
					)
				}
			}
		}
		Spacer(modifier = Modifier.height(10.dp))
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.End
		) {
			Button(
				onClick = if (isAuth) onRelogin else onRefresh,
				enabled = !display.loading,
				shape = appCornerShape(12.dp),
				modifier = Modifier.height(40.dp),
				contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
			) {
				Text(
					text = if (isAuth) t.relogin else t.retry,
					style = MaterialTheme.typography.labelLarge
				)
			}
		}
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
	Column(
		modifier = Modifier
			.fillMaxWidth()
			.appCardSurface(cornerRadius = 22.dp)
			.clickable(
				onClickLabel = t.refreshStats,
				role = Role.Button,
				onClick = onRefresh
			)
	) {
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 14.dp, vertical = 12.dp),
				verticalAlignment = Alignment.CenterVertically
			) {
				Text(
					text = t.cachedTotal(formatGib(audioBytes), songs),
					style = numberStyle,
					fontWeight = FontWeight.SemiBold,
					modifier = Modifier.weight(1f)
				)
				Icon(
					imageVector = Icons.Filled.Refresh,
					contentDescription = null,
					tint = MaterialTheme.colorScheme.onSurfaceVariant,
					modifier = Modifier.size(20.dp)
				)
			}
			SubtleDivider()
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 8.dp, vertical = 10.dp)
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
					.padding(horizontal = 14.dp, vertical = 10.dp),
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
					.padding(horizontal = 14.dp, vertical = 10.dp)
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
	Box(
		modifier = modifier
			.height(48.dp)
			.clip(shape)
			.background(scheme.background)
			.border(
				width = if (selected) 3.dp else 1.dp,
				color = if (selected) MaterialTheme.colorScheme.onSurface
				else MaterialTheme.colorScheme.outline,
				shape = shape
			)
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
