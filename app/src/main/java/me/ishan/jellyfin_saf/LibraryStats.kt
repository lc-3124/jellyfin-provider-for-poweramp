// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf

import org.jellyfin.sdk.api.client.exception.InvalidContentException
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.exception.TimeoutException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

enum class LibraryStatsSource { SERVER, LOCAL_DB }

/** 资料库统计值；[source] 区分服务器返回值与本地 DB 回退值。 */
data class LibraryStats(
	val albums: Int,
	val tracks: Int,
	val source: LibraryStatsSource,
	val fetchedAt: Long
)

enum class LibraryStatsError {
	NOT_AUTHENTICATED,
	UNAUTHORIZED,
	TIMEOUT,
	NETWORK,
	HTTP,
	INVALID_RESPONSE,
	UNKNOWN
}

sealed interface LibraryStatsResult {
	data class Success(val stats: LibraryStats) : LibraryStatsResult
	data class Failure(
		val error: LibraryStatsError,
		val detail: String? = null
	) : LibraryStatsResult
}

/**
 * 统计页状态。失败时保留 [lastSuccess]（上次成功的服务器值），
 * 绝不把失败写成 0；[localFallback] 只在没有 lastSuccess 时展示。
 */
data class LibraryStatsState(
	val lastSuccess: LibraryStats? = null,
	val localFallback: LibraryStats? = null,
	val loading: Boolean = false,
	val error: LibraryStatsError? = null,
	val errorDetail: String? = null,
	val lastAttemptAt: Long? = null,
	val consecutiveFailures: Int = 0
)

/** UI 渲染用的解析结果；把“上次成功/本地回退/仅报错”的优先级集中在这里。 */
data class LibraryStatsDisplay(
	val serverStats: LibraryStats?,
	val localStats: LibraryStats?,
	val loading: Boolean,
	val stale: Boolean,
	val error: LibraryStatsError?,
	val errorDetail: String?
)

fun classifyLibraryStatsError(error: Throwable): LibraryStatsError {
	val chain = generateSequence(error) { it.cause }.take(10).toList()
	val invalidStatus = chain.filterIsInstance<InvalidStatusException>().firstOrNull()
	if (invalidStatus != null) {
		return if (invalidStatus.status == 401 || invalidStatus.status == 403) {
			LibraryStatsError.UNAUTHORIZED
		} else {
			LibraryStatsError.HTTP
		}
	}
	if (chain.any { it is SocketTimeoutException || it is TimeoutException }) {
		return LibraryStatsError.TIMEOUT
	}
	if (chain.any { it is InvalidContentException }) {
		return LibraryStatsError.INVALID_RESPONSE
	}
	if (chain.any { it is UnknownHostException || it is ConnectException || it is IOException }) {
		return LibraryStatsError.NETWORK
	}
	return LibraryStatsError.UNKNOWN
}

fun LibraryStatsState.beginLoad(now: Long): LibraryStatsState =
	copy(loading = true, error = null, errorDetail = null, lastAttemptAt = now)

fun LibraryStatsState.applyResult(
	result: LibraryStatsResult,
	localStats: LibraryStats?,
	now: Long
): LibraryStatsState = when (result) {
	is LibraryStatsResult.Success -> copy(
		lastSuccess = result.stats,
		localFallback = null,
		loading = false,
		error = null,
		errorDetail = null,
		lastAttemptAt = now,
		consecutiveFailures = 0
	)
	
	is LibraryStatsResult.Failure -> copy(
		localFallback = if (lastSuccess == null) localStats else null,
		loading = false,
		error = result.error,
		errorDetail = result.detail,
		lastAttemptAt = now,
		consecutiveFailures = consecutiveFailures + 1
	)
}

fun resolveLibraryStatsDisplay(state: LibraryStatsState): LibraryStatsDisplay {
	val server = state.lastSuccess
	return LibraryStatsDisplay(
		serverStats = server,
		// 有上次成功值时只展示它+错误提示，不再用本地回退值混淆
		localStats = if (server == null) state.localFallback else null,
		loading = state.loading,
		stale = server != null && state.error != null,
		error = state.error,
		errorDetail = state.errorDetail
	)
}

/** 回前台时是否应自动刷新：失败立即可刷，成功则按 [minIntervalMs] 节流。 */
fun shouldAutoRefresh(
	state: LibraryStatsState,
	now: Long,
	minIntervalMs: Long = 60_000L
): Boolean {
	if (state.loading) return false
	val last = state.lastAttemptAt ?: return true
	return state.error != null || now - last >= minIntervalMs
}

/**
 * 扫描前是否需要全量。服务器统计失败（serverTracks == null）时不能当成 0，
 * 否则会被误判成“数量不一致”而触发无谓的全量扫描。
 */
internal fun decideNeedFull(
	mode: JellyfinClientManager.ScanMode,
	hasCursor: Boolean,
	dbCount: Int,
	missingPaths: Int,
	serverTracks: Int?,
	orphanTolerance: Int = 20
): Boolean {
	val consistent = serverTracks != null && dbCount > 0 &&
		(serverTracks - dbCount) in 0..orphanTolerance
	return mode == JellyfinClientManager.ScanMode.FULL ||
		!hasCursor ||
		dbCount == 0 ||
		(mode == JellyfinClientManager.ScanMode.AUTO && serverTracks != null && !consistent) ||
		missingPaths > orphanTolerance
}
