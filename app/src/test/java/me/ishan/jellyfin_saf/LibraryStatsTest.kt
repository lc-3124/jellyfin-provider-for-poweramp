// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf

import org.jellyfin.sdk.api.client.exception.InvalidContentException
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.exception.TimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class LibraryStatsTest {
	private fun serverStats(albums: Int = 100, tracks: Int = 2000, at: Long = 1_000L) =
		LibraryStats(albums, tracks, LibraryStatsSource.SERVER, at)
	
	private fun localStats(albums: Int = 90, tracks: Int = 1800, at: Long = 2_000L) =
		LibraryStats(albums, tracks, LibraryStatsSource.LOCAL_DB, at)
	
	@Test
	fun successZeroIsRealZero() {
		val result = LibraryStatsResult.Success(serverStats(0, 0))
		val state = LibraryStatsState().beginLoad(100L).applyResult(result, null, 200L)
		
		val display = resolveLibraryStatsDisplay(state)
		val stats = requireNotNull(display.serverStats)
		assertEquals(0, stats.albums)
		assertEquals(0, stats.tracks)
		assertFalse(display.stale)
		assertNull(display.error)
		assertEquals(0, state.consecutiveFailures)
	}
	
	@Test
	fun successMapsServerValues() {
		val result = LibraryStatsResult.Success(serverStats(123, 4567))
		val state = LibraryStatsState().beginLoad(100L).applyResult(result, localStats(), 200L)
		
		val stats = requireNotNull(state.lastSuccess)
		assertEquals(123, stats.albums)
		assertEquals(4567, stats.tracks)
		assertEquals(LibraryStatsSource.SERVER, stats.source)
		assertNull(state.localFallback)
		assertNull(resolveLibraryStatsDisplay(state).localStats)
	}
	
	@Test
	fun failureKeepsLastSuccessAndNeverTurnsZero() {
		val previous = serverStats(321, 6543)
		val state = LibraryStatsState(lastSuccess = previous)
			.beginLoad(100L)
			.applyResult(
				LibraryStatsResult.Failure(LibraryStatsError.TIMEOUT, "timeout"),
				localStats(),
				200L
			)
		
		val display = resolveLibraryStatsDisplay(state)
		assertEquals(previous, display.serverStats)
		assertTrue(display.stale)
		assertEquals(LibraryStatsError.TIMEOUT, display.error)
		assertNull(display.localStats)
		assertEquals(1, state.consecutiveFailures)
	}
	
	@Test
	fun failureWithoutLastSuccessUsesLocalFallback() {
		val local = localStats()
		val state = LibraryStatsState()
			.beginLoad(100L)
			.applyResult(
				LibraryStatsResult.Failure(LibraryStatsError.NETWORK, "offline"),
				local,
				200L
			)
		
		val display = resolveLibraryStatsDisplay(state)
		assertNull(display.serverStats)
		assertEquals(local, display.localStats)
		assertEquals(LibraryStatsError.NETWORK, display.error)
		assertFalse(display.stale)
	}
	
	@Test
	fun failureWithoutAnyDataShowsErrorOnly() {
		val state = LibraryStatsState()
			.beginLoad(100L)
			.applyResult(
				LibraryStatsResult.Failure(LibraryStatsError.UNAUTHORIZED, "401"),
				null,
				200L
			)
		
		val display = resolveLibraryStatsDisplay(state)
		assertNull(display.serverStats)
		assertNull(display.localStats)
		assertEquals(LibraryStatsError.UNAUTHORIZED, display.error)
	}
	
	@Test
	fun retryKeepsPreviousValueAndSuccessClearsError() {
		val previous = serverStats()
		val failed = LibraryStatsState(lastSuccess = previous)
			.beginLoad(100L)
			.applyResult(LibraryStatsResult.Failure(LibraryStatsError.HTTP), null, 200L)
		val retrying = failed.beginLoad(300L)
		
		assertTrue(retrying.loading)
		assertEquals(previous, retrying.lastSuccess)
		assertNull(retrying.error)
		assertEquals(1, retrying.consecutiveFailures)
		
		val recovered = retrying.applyResult(
			LibraryStatsResult.Success(serverStats(101, 2001)),
			null,
			400L
		)
		assertFalse(recovered.loading)
		assertNull(recovered.error)
		assertEquals(0, recovered.consecutiveFailures)
		assertEquals(101, recovered.lastSuccess!!.albums)
	}
	
	@Test
	fun consecutiveFailuresIncrement() {
		val failed = LibraryStatsState()
			.beginLoad(100L)
			.applyResult(LibraryStatsResult.Failure(LibraryStatsError.NETWORK), null, 200L)
		val failedAgain = failed.beginLoad(300L)
			.applyResult(LibraryStatsResult.Failure(LibraryStatsError.TIMEOUT), null, 400L)
		assertEquals(2, failedAgain.consecutiveFailures)
	}
	
	@Test
	fun autoRefreshIsThrottledAndImmediateAfterFailure() {
		val now = 1_000_000L
		assertTrue(shouldAutoRefresh(LibraryStatsState(), now))
		
		val loading = LibraryStatsState(loading = true, lastAttemptAt = now - 100_000L, error = LibraryStatsError.NETWORK)
		assertFalse(shouldAutoRefresh(loading, now))
		
		val recentSuccess = LibraryStatsState(
			lastSuccess = serverStats(at = now),
			lastAttemptAt = now - 30_000L
		)
		assertFalse(shouldAutoRefresh(recentSuccess, now))
		assertTrue(shouldAutoRefresh(recentSuccess, now, minIntervalMs = 10_000L))
		
		val recentFailure = LibraryStatsState(
			lastSuccess = serverStats(),
			lastAttemptAt = now - 1_000L,
			error = LibraryStatsError.NETWORK
		)
		assertTrue(shouldAutoRefresh(recentFailure, now))
	}
	
	@Test
	fun classifyAuthAndHttpStatus() {
		assertEquals(
			LibraryStatsError.UNAUTHORIZED,
			classifyLibraryStatsError(InvalidStatusException(401, null))
		)
		assertEquals(
			LibraryStatsError.UNAUTHORIZED,
			classifyLibraryStatsError(InvalidStatusException(403, null))
		)
		assertEquals(
			LibraryStatsError.HTTP,
			classifyLibraryStatsError(InvalidStatusException(500, RuntimeException("boom")))
		)
		assertEquals(
			LibraryStatsError.HTTP,
			classifyLibraryStatsError(RuntimeException(InvalidStatusException(404, null)))
		)
	}
	
	@Test
	fun classifyNetworkTimeoutAndContentErrors() {
		assertEquals(
			LibraryStatsError.TIMEOUT,
			classifyLibraryStatsError(SocketTimeoutException("read timed out"))
		)
		assertEquals(
			LibraryStatsError.TIMEOUT,
			classifyLibraryStatsError(TimeoutException())
		)
		assertEquals(
			LibraryStatsError.NETWORK,
			classifyLibraryStatsError(UnknownHostException("music.example"))
		)
		assertEquals(
			LibraryStatsError.NETWORK,
			classifyLibraryStatsError(ConnectException("refused"))
		)
		assertEquals(
			LibraryStatsError.NETWORK,
			classifyLibraryStatsError(IOException("connection reset"))
		)
		assertEquals(
			LibraryStatsError.INVALID_RESPONSE,
			classifyLibraryStatsError(InvalidContentException("bad body", null))
		)
		assertEquals(
			LibraryStatsError.UNKNOWN,
			classifyLibraryStatsError(IllegalStateException("unexpected"))
		)
	}
	
	@Test
	fun failedStatsDoesNotForceFullScan() {
		val mode = JellyfinClientManager.ScanMode.AUTO
		
		assertFalse(decideNeedFull(mode, hasCursor = true, dbCount = 100, missingPaths = 0, serverTracks = null))
		assertFalse(decideNeedFull(mode, hasCursor = true, dbCount = 100, missingPaths = 0, serverTracks = 100))
		assertFalse(decideNeedFull(mode, hasCursor = true, dbCount = 100, missingPaths = 0, serverTracks = 110))
		assertTrue(decideNeedFull(mode, hasCursor = true, dbCount = 100, missingPaths = 0, serverTracks = 130))
		assertTrue(decideNeedFull(mode, hasCursor = true, dbCount = 100, missingPaths = 0, serverTracks = 90))
		assertTrue(decideNeedFull(mode, hasCursor = false, dbCount = 100, missingPaths = 0, serverTracks = 100))
		assertTrue(decideNeedFull(mode, hasCursor = true, dbCount = 0, missingPaths = 0, serverTracks = 100))
		assertTrue(decideNeedFull(mode, hasCursor = true, dbCount = 100, missingPaths = 21, serverTracks = 100))
		assertFalse(decideNeedFull(
			JellyfinClientManager.ScanMode.INCREMENTAL,
			hasCursor = true, dbCount = 100, missingPaths = 0, serverTracks = null
		))
		assertTrue(decideNeedFull(
			JellyfinClientManager.ScanMode.FULL,
			hasCursor = true, dbCount = 100, missingPaths = 0, serverTracks = 100
		))
	}
}
