package com.jellycine.player.core

import com.jellycine.data.model.ChapterInfo
import com.jellycine.data.model.PlaybackSegmentSource
import com.jellycine.data.model.PlaybackSegmentWindow

object PlaybackMarkerUtils {
    fun buildChapterMarkers(chapters: List<ChapterInfo>?): List<ChapterMarker> {
        return chapters
            ?.mapNotNull { chapter ->
                val positionMs = chapter.startPositionTicks
                    ?.takeIf { it >= 0L }
                    ?.div(10_000L)
                    ?: return@mapNotNull null
                ChapterMarker(
                    positionMs = positionMs,
                    label = chapter.name?.trim()?.takeIf { it.isNotEmpty() }
                )
            }
            ?.distinctBy { it.positionMs }
            ?.sortedBy { it.positionMs }
            .orEmpty()
    }

    fun extractIntroWindow(chapters: List<ChapterInfo>?): PlaybackSegmentWindow? {
        val chapterList = chapters
            ?.mapNotNull { chapter ->
                val positionMs = chapter.startPositionTicks
                    ?.takeIf { it >= 0L }
                    ?.div(10_000L)
                    ?: return@mapNotNull null
                chapter to positionMs
            }
            ?.sortedBy { it.second }
            .orEmpty()

        if (chapterList.isEmpty()) return null

        val introStartIndex = chapterList.indexOfFirst { (chapter, _) ->
            chapter.isIntroStartMarker()
        }
        if (introStartIndex == -1) return null

        val introStartMs = chapterList[introStartIndex].second
        val explicitIntroEndMs = chapterList
            .drop(introStartIndex + 1)
            .firstOrNull { (chapter, _) -> chapter.isIntroEndMarker() }
            ?.second
        val fallbackIntroEndMs = chapterList
            .getOrNull(introStartIndex + 1)
            ?.second
        val introEndMs = explicitIntroEndMs ?: fallbackIntroEndMs

        return introEndMs
            ?.takeIf { it > introStartMs }
            ?.let {
                PlaybackSegmentWindow(
                    startMs = introStartMs,
                    endMs = it,
                    source = PlaybackSegmentSource.SERVER_MARKER
                )
            }
    }

    fun extractCreditsWindow(chapters: List<ChapterInfo>?): PlaybackSegmentWindow? {
        val chapterList = chapters
            ?.mapNotNull { chapter ->
                val positionMs = chapter.startPositionTicks
                    ?.takeIf { it >= 0L }
                    ?.div(10_000L)
                    ?: return@mapNotNull null
                chapter to positionMs
            }
            ?.sortedBy { it.second }
            .orEmpty()

        if (chapterList.isEmpty()) return null

        val creditsStartIndex = chapterList.indexOfLast { (chapter, _) ->
            chapter.isCreditsStartMarker()
        }
        if (creditsStartIndex == -1) return null

        val creditsStartMs = chapterList[creditsStartIndex].second
        val explicitCreditsEndMs = chapterList
            .drop(creditsStartIndex + 1)
            .firstOrNull { (chapter, _) -> chapter.isCreditsEndMarker() }
            ?.second
            ?.takeIf { it > creditsStartMs }

        return PlaybackSegmentWindow(
            startMs = creditsStartMs,
            endMs = explicitCreditsEndMs,
            source = PlaybackSegmentSource.SERVER_MARKER
        )
    }

    private fun ChapterInfo.isIntroStartMarker(): Boolean {
        val typeKey = markerType.markerKey()
        if (typeKey == "introstart" || typeKey == "intro") return true
        val nameKey = name.markerKey()
        return nameKey == "intro" ||
            nameKey == "introstart" ||
            nameKey == "opening" ||
            nameKey == "op" ||
            nameKey == "片头" ||
            nameKey == "片头曲" ||
            nameKey == "片头开始"
    }

    private fun ChapterInfo.isIntroEndMarker(): Boolean {
        val typeKey = markerType.markerKey()
        if (typeKey == "introend") return true
        val nameKey = name.markerKey()
        return nameKey == "introend" || nameKey == "片头结束"
    }

    private fun ChapterInfo.isCreditsStartMarker(): Boolean {
        val typeKey = markerType.markerKey()
        if (typeKey == "creditsstart" || typeKey == "credits" || typeKey == "outro") return true
        val nameKey = name.markerKey()
        return nameKey == "credits" ||
            nameKey == "creditsstart" ||
            nameKey == "ending" ||
            nameKey == "ed" ||
            nameKey == "outro" ||
            nameKey == "片尾" ||
            nameKey == "片尾曲" ||
            nameKey == "片尾开始"
    }

    private fun ChapterInfo.isCreditsEndMarker(): Boolean {
        val typeKey = markerType.markerKey()
        if (typeKey == "creditsend") return true
        val nameKey = name.markerKey()
        return nameKey == "creditsend" || nameKey == "片尾结束"
    }

    private fun String?.markerKey(): String {
        return this
            ?.lowercase()
            ?.filterNot { it.isWhitespace() || it == '_' || it == '-' }
            .orEmpty()
    }
}
