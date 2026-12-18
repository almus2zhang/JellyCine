package com.jellycine.shared.preferences

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

class Preferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "jellycine_download_prefs"
        private const val KEY_WIFI_ONLY_DOWNLOADS = "wifi_only_downloads"
        private const val KEY_FEATURE_CAROUSEL_ENABLED = "feature_carousel_enabled"
        private const val KEY_FEATURE_CAROUSEL_HEIGHT = "feature_carousel_height"
        private const val KEY_POSTER_ENHANCERS_ENABLED = "poster_enhancers_enabled"
        private const val KEY_CONTINUE_WATCHING_ENABLED = "continue_watching_enabled"
        private const val KEY_NEXT_UP_ENABLED = "next_up_enabled"
        private const val KEY_USE_MY_MEDIA_TAB = "use_my_media_tab"
        private const val KEY_MERGE_VERSIONS_ENABLED = "merge_versions_enabled"
        private const val KEY_SEERR_STUDIOS_ENABLED = "seerr_studios_enabled"
        private const val KEY_SEERR_NETWORKS_ENABLED = "seerr_networks_enabled"
        private const val KEY_FEATURE_CAROUSEL_AUTOPLAY_TRAILERS = "feature_carousel_autoplay_trailers"
        private const val KEY_DISCORD_RPC_ENABLED = "discord_rpc_enabled"
        private const val KEY_FOLDER_VIEW_LAYOUT_MODE = "folder_view_layout_mode"
        private const val KEY_FOLDER_VIEW_DIRECT_PLAY = "folder_view_direct_play"
        private const val KEY_NO_IMAGE_MODE_ENABLED = "no_image_mode_enabled"
        private const val KEY_IGNORED_OTA_VERSION = "ignored_ota_version"
        private const val KEY_IPTV_M3U_URL = "iptv_m3u_url"
        private const val KEY_IPTV_EPG_URL = "iptv_epg_url"
        private const val KEY_IPTV_FAVORITE_CHANNELS = "iptv_favorite_channels"
        private const val KEY_IPTV_LAST_CHANNEL_ID = "iptv_last_channel_id"
        private const val KEY_VIEW_ALL_DISPLAY_STYLE = "view_all_display_style"

        const val FOLDER_LAYOUT_MODE_GRID = "grid"
        const val FOLDER_LAYOUT_MODE_LIST = "list"

        const val FEATURE_CAROUSEL_HEIGHT_LARGE = "large"
        const val FEATURE_CAROUSEL_HEIGHT_MEDIUM = "medium"
        const val FEATURE_CAROUSEL_HEIGHT_SMALL = "small"

        const val VIEW_ALL_STYLE_LARGE = "large"
        const val VIEW_ALL_STYLE_MEDIUM = "medium"
        const val VIEW_ALL_STYLE_SMALL = "small"
        const val VIEW_ALL_STYLE_BANNER = "banner"
    }

    fun isWifiOnlyDownloadsEnabled(): Boolean {
        return prefs.getBoolean(KEY_WIFI_ONLY_DOWNLOADS, false)
    }

    fun setWifiOnlyDownloadsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOADS, enabled).apply()
    }

    fun isFeatureCarouselEnabled(): Boolean {
        return prefs.getBoolean(KEY_FEATURE_CAROUSEL_ENABLED, true)
    }

    fun setFeatureCarouselEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FEATURE_CAROUSEL_ENABLED, enabled).apply()
    }

    fun FeatureCarouselEnabled(): Flow<Boolean> = callbackFlow {
        trySend(isFeatureCarouselEnabled())

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_FEATURE_CAROUSEL_ENABLED) {
                trySend(isFeatureCarouselEnabled())
            }
        }

        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun getFeatureCarouselHeight(): String {
        return normalizeFeatureCarouselHeight(
            prefs.getString(KEY_FEATURE_CAROUSEL_HEIGHT, FEATURE_CAROUSEL_HEIGHT_LARGE)
        )
    }

    fun setFeatureCarouselHeight(height: String) {
        prefs.edit()
            .putString(KEY_FEATURE_CAROUSEL_HEIGHT, normalizeFeatureCarouselHeight(height))
            .apply()
    }

    fun FeatureCarouselHeight(): Flow<String> = callbackFlow {
        trySend(getFeatureCarouselHeight())

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_FEATURE_CAROUSEL_HEIGHT) {
                trySend(getFeatureCarouselHeight())
            }
        }

        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun isAutoplayTrailersEnabled(): Boolean {
        return prefs.getBoolean(KEY_FEATURE_CAROUSEL_AUTOPLAY_TRAILERS, false)
    }

    fun setFeatureCarouselAutoplayTrailersEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FEATURE_CAROUSEL_AUTOPLAY_TRAILERS, enabled).apply()
    }

    fun autoplayTrailersEnabled(): Flow<Boolean> = callbackFlow {
        trySend(isAutoplayTrailersEnabled())

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_FEATURE_CAROUSEL_AUTOPLAY_TRAILERS) {
                trySend(isAutoplayTrailersEnabled())
            }
        }

        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun isPosterEnhancersEnabled(): Boolean {
        return prefs.getBoolean(KEY_POSTER_ENHANCERS_ENABLED, false)
    }

    fun setPosterEnhancersEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_POSTER_ENHANCERS_ENABLED, enabled).apply()
    }

    fun PosterEnhancersEnabled(): Flow<Boolean> = callbackFlow {
        trySend(isPosterEnhancersEnabled())

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_POSTER_ENHANCERS_ENABLED) {
                trySend(isPosterEnhancersEnabled())
            }
        }

        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun isContinueWatchingEnabled(): Boolean {
        return prefs.getBoolean(KEY_CONTINUE_WATCHING_ENABLED, true)
    }

    fun setContinueWatchingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONTINUE_WATCHING_ENABLED, enabled).apply()
    }

    fun ContinueWatchingEnabled(): Flow<Boolean> = callbackFlow {
        trySend(isContinueWatchingEnabled())

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_CONTINUE_WATCHING_ENABLED) {
                trySend(isContinueWatchingEnabled())
            }
        }

        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun isNextUpEnabled(): Boolean {
        return prefs.getBoolean(KEY_NEXT_UP_ENABLED, false)
    }

    fun setNextUpEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NEXT_UP_ENABLED, enabled).apply()
    }

    fun NextUpEnabled(): Flow<Boolean> = callbackFlow {
        trySend(isNextUpEnabled())

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_NEXT_UP_ENABLED) {
                trySend(isNextUpEnabled())
            }
        }

        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun isUseMyMediaTabEnabled(): Boolean {
        return prefs.getBoolean(KEY_USE_MY_MEDIA_TAB, false)
    }

    fun setUseMyMediaTabEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_USE_MY_MEDIA_TAB, enabled).apply()
    }

    fun UseMyMediaTabEnabled(): Flow<Boolean> = callbackFlow {
        trySend(isUseMyMediaTabEnabled())

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_USE_MY_MEDIA_TAB) {
                trySend(isUseMyMediaTabEnabled())
            }
        }

        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun isMergeVersionsEnabled(): Boolean {
        return prefs.getBoolean(KEY_MERGE_VERSIONS_ENABLED, false)
    }

    fun setMergeVersionsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MERGE_VERSIONS_ENABLED, enabled).apply()
    }

    fun MergeVersionsEnabled(): Flow<Boolean> = callbackFlow {
        trySend(isMergeVersionsEnabled())

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_MERGE_VERSIONS_ENABLED) {
                trySend(isMergeVersionsEnabled())
            }
        }

        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun isSeerrStudiosEnabled(): Boolean {
        return prefs.getBoolean(KEY_SEERR_STUDIOS_ENABLED, true)
    }

    fun setSeerrStudiosEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SEERR_STUDIOS_ENABLED, enabled).apply()
    }

    fun SeerrStudiosEnabled(): Flow<Boolean> = callbackFlow {
        trySend(isSeerrStudiosEnabled())

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_SEERR_STUDIOS_ENABLED) {
                trySend(isSeerrStudiosEnabled())
            }
        }

        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun isSeerrNetworksEnabled(): Boolean {
        return prefs.getBoolean(KEY_SEERR_NETWORKS_ENABLED, true)
    }

    fun setSeerrNetworksEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SEERR_NETWORKS_ENABLED, enabled).apply()
    }

    fun SeerrNetworksEnabled(): Flow<Boolean> = callbackFlow {
        trySend(isSeerrNetworksEnabled())

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_SEERR_NETWORKS_ENABLED) {
                trySend(isSeerrNetworksEnabled())
            }
        }

        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun isDiscordRpcEnabled(): Boolean {
        return prefs.getBoolean(KEY_DISCORD_RPC_ENABLED, true)
    }

    fun setDiscordRpcEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DISCORD_RPC_ENABLED, enabled).apply()
    }

    fun discordRpcEnabled(): Flow<Boolean> = callbackFlow {
        trySend(isDiscordRpcEnabled())

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_DISCORD_RPC_ENABLED) {
                trySend(isDiscordRpcEnabled())
            }
        }

        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun getFolderViewLayoutMode(): String {
        return prefs.getString(KEY_FOLDER_VIEW_LAYOUT_MODE, FOLDER_LAYOUT_MODE_GRID) ?: FOLDER_LAYOUT_MODE_GRID
    }

    fun setFolderViewLayoutMode(mode: String) {
        prefs.edit().putString(KEY_FOLDER_VIEW_LAYOUT_MODE, mode).apply()
    }

    fun isFolderViewDirectPlayEnabled(): Boolean {
        return prefs.getBoolean(KEY_FOLDER_VIEW_DIRECT_PLAY, true)
    }

    fun setFolderViewDirectPlayEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FOLDER_VIEW_DIRECT_PLAY, enabled).apply()
    }

    fun isNoImageModeEnabled(): Boolean {
        return prefs.getBoolean(KEY_NO_IMAGE_MODE_ENABLED, false)
    }

    fun setNoImageModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NO_IMAGE_MODE_ENABLED, enabled).apply()
    }

    fun NoImageModeEnabled(): Flow<Boolean> = callbackFlow {
        trySend(isNoImageModeEnabled())

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_NO_IMAGE_MODE_ENABLED) {
                trySend(isNoImageModeEnabled())
            }
        }

        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun getIgnoredOtaVersion(): Int {
        return prefs.getInt(KEY_IGNORED_OTA_VERSION, 0)
    }

    fun setIgnoredOtaVersion(versionCode: Int) {
        prefs.edit().putInt(KEY_IGNORED_OTA_VERSION, versionCode).apply()
    }

    fun clearIgnoredOtaVersion() {
        prefs.edit().remove(KEY_IGNORED_OTA_VERSION).apply()
    }

    fun getIptvM3uUrl(): String {
        return prefs.getString(KEY_IPTV_M3U_URL, "") ?: ""
    }

    fun setIptvM3uUrl(url: String) {
        prefs.edit().putString(KEY_IPTV_M3U_URL, url.trim()).apply()
    }

    fun IptvM3uUrl(): Flow<String> = callbackFlow {
        trySend(getIptvM3uUrl())
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_IPTV_M3U_URL) {
                trySend(getIptvM3uUrl())
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun getIptvEpgUrl(): String {
        return prefs.getString(KEY_IPTV_EPG_URL, "") ?: ""
    }

    fun setIptvEpgUrl(url: String) {
        prefs.edit().putString(KEY_IPTV_EPG_URL, url.trim()).apply()
    }

    fun getIptvFavoriteChannels(): Set<String> {
        return prefs.getStringSet(KEY_IPTV_FAVORITE_CHANNELS, emptySet())?.toSet() ?: emptySet()
    }

    fun setIptvFavoriteChannels(channels: Set<String>) {
        prefs.edit().putStringSet(KEY_IPTV_FAVORITE_CHANNELS, channels).apply()
    }

    fun getIptvLastChannelId(): String {
        return prefs.getString(KEY_IPTV_LAST_CHANNEL_ID, "") ?: ""
    }

    fun setIptvLastChannelId(channelId: String) {
        prefs.edit().putString(KEY_IPTV_LAST_CHANNEL_ID, channelId).apply()
    }

    fun getViewAllDisplayStyle(): String {
        return normalizeViewAllDisplayStyle(
            prefs.getString(KEY_VIEW_ALL_DISPLAY_STYLE, VIEW_ALL_STYLE_LARGE)
        )
    }

    fun setViewAllDisplayStyle(style: String) {
        prefs.edit()
            .putString(KEY_VIEW_ALL_DISPLAY_STYLE, normalizeViewAllDisplayStyle(style))
            .apply()
    }

    fun ViewAllDisplayStyle(): Flow<String> = callbackFlow {
        trySend(getViewAllDisplayStyle())

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_VIEW_ALL_DISPLAY_STYLE) {
                trySend(getViewAllDisplayStyle())
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    private fun normalizeViewAllDisplayStyle(style: String?): String {
        return when (style) {
            VIEW_ALL_STYLE_MEDIUM -> VIEW_ALL_STYLE_MEDIUM
            VIEW_ALL_STYLE_SMALL -> VIEW_ALL_STYLE_SMALL
            VIEW_ALL_STYLE_BANNER -> VIEW_ALL_STYLE_BANNER
            else -> VIEW_ALL_STYLE_LARGE
        }
    }

    private fun normalizeFeatureCarouselHeight(height: String?): String {
        return when (height) {
            FEATURE_CAROUSEL_HEIGHT_SMALL -> FEATURE_CAROUSEL_HEIGHT_SMALL
            FEATURE_CAROUSEL_HEIGHT_MEDIUM -> FEATURE_CAROUSEL_HEIGHT_MEDIUM
            else -> FEATURE_CAROUSEL_HEIGHT_LARGE
        }
    }
}