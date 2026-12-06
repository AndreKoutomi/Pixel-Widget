package com.pixelclock.studio.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdaterTest {

  @Test
  fun normalizeVersion_stripsLeadingPrefixAndWhitespace() {
    assertEquals("1.2.3", GitHubUpdater.normalizeVersion("v1.2.3"))
    assertEquals("2.0", GitHubUpdater.normalizeVersion(" V2.0 "))
    assertEquals("1.0.0", GitHubUpdater.normalizeVersion("1.0.0"))
  }

  @Test
  fun isRemoteNewer_detectsMajorMinorPatchUpgrades() {
    assertTrue(GitHubUpdater.isRemoteNewer("1.1", "1.0"))
    assertTrue(GitHubUpdater.isRemoteNewer("1.0.1", "1.0"))
    assertTrue(GitHubUpdater.isRemoteNewer("2.0.0", "1.9.9"))
  }

  @Test
  fun isRemoteNewer_returnsFalseForSameOrOlderVersions() {
    assertFalse(GitHubUpdater.isRemoteNewer("1.0", "1.0"))
    assertFalse(GitHubUpdater.isRemoteNewer("1.0.0", "1.0"))
    assertFalse(GitHubUpdater.isRemoteNewer("0.9.9", "1.0"))
    assertFalse(GitHubUpdater.isRemoteNewer("1.1", "1.2"))
  }

  @Test
  fun isAllowedGitHubUrl_acceptsOnlyOfficialHttpsGitHubHosts() {
    assertTrue(GitHubUpdater.isAllowedGitHubUrl("https://github.com/AndreKoutomi/Pixel-Widget/releases/download/v1.0/app.apk"))
    assertTrue(GitHubUpdater.isAllowedGitHubUrl("https://objects.githubusercontent.com/github-production-release-asset/123"))
    assertFalse(GitHubUpdater.isAllowedGitHubUrl("http://github.com/AndreKoutomi/Pixel-Widget"))
    assertFalse(GitHubUpdater.isAllowedGitHubUrl("https://evil-github.com/malware.apk"))
    assertFalse(GitHubUpdater.isAllowedGitHubUrl("file:///sdcard/evil.apk"))
  }

  @Test
  fun formatBriefReleaseNotes_stripsTechnicalNoiseAndLimitsLines() {
    val raw = """
      ## What's Changed
      * feat(optical-glass): add 2D SDF OpticalGlassGlyphEngine by @AndreKoutomi in https://github.com/org/repo/pull/1
      * fix: smooth return transition (#2)
      * refactor(styles): clean background cards
      * chore: bump deps
      * docs: update readme
      **Full Changelog**: https://github.com/org/repo/compare/v1.0...v1.1
    """.trimIndent()
    val formatted = GitHubUpdater.formatBriefReleaseNotes(raw, maxLines = 3)
    val lines = formatted.lines()
    assertEquals(3, lines.size)
    assertTrue(lines[0].startsWith("• add 2D SDF OpticalGlassGlyphEngine"))
    assertEquals("• smooth return transition", lines[1])
    assertEquals("• clean background cards", lines[2])
  }
}
