// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf

import kotlinx.serialization.Serializable

@Serializable
enum class ContentState {
	COMPLETE, PARTIAL
}