package com.nullnumber1.aifit

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the merged debug manifest against permissions and hardware filters pulled in by libraries.
 */
class MergedManifestGuardTest {
  private val manifest =
    File("build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml")

  @Test
  fun `merged manifest asks only for the permissions the app uses`() {
    val permissions = elements("uses-permission").map { it.getAttribute("android:name") }.toSet()

    assertTrue(android.Manifest.permission.INTERNET in permissions)
    assertTrue(android.Manifest.permission.ACCESS_NETWORK_STATE in permissions)
    assertTrue(android.Manifest.permission.ACCESS_COARSE_LOCATION in permissions)
    assertFalse(android.Manifest.permission.ACCESS_WIFI_STATE in permissions)
    assertFalse(android.Manifest.permission.ACCESS_FINE_LOCATION in permissions)
    assertFalse(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION in permissions)
  }

  @Test
  fun `merged manifest does not filter devices by a required hardware feature`() {
    val required =
      elements("uses-feature")
        .filter { it.getAttribute("android:required") != "false" }
        .map { it.getAttribute("android:name") }
        .toSet()

    assertFalse("android.hardware.vulkan.version" in required)
  }

  private fun elements(tag: String): List<org.w3c.dom.Element> {
    assertTrue("merged manifest is missing: ${manifest.path}", manifest.exists())
    val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifest)
    val nodes = document.getElementsByTagName(tag)
    return (0 until nodes.length).map { nodes.item(it) as org.w3c.dom.Element }
  }
}
