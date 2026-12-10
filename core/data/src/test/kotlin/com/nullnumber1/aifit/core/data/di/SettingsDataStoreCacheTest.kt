package com.nullnumber1.aifit.core.data.di

import android.app.Application
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.lang.ref.WeakReference
import java.lang.reflect.Modifier
import java.util.ArrayDeque
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SettingsDataStoreCacheTest {
  @get:Rule val tmpFolder = TemporaryFolder()

  @Test
  fun `repeated call on the same application returns the same DataStore`() {
    val app = applicationWithDir("same")
    val store = app.settingsDataStore()
    assertSame(store, app.settingsDataStore())
  }

  @Test
  fun `applications with different filesDir get different DataStores`() {
    val first = applicationWithDir("first").settingsDataStore()
    val second = applicationWithDir("second").settingsDataStore()
    assertNotSame(first, second)
  }

  @Test
  fun `applications sharing a settings file get the single DataStore for that file`() {
    val dir = tmpFolder.newFolder("shared")
    val first = DirApplication(dir).settingsDataStore()
    val second = DirApplication(dir).settingsDataStore()
    assertSame(first, second)
  }

  @Test
  fun `cached DataStore does not keep its application alive`() {
    val reference = storeAndForgetApplication()
    repeat(8) { System.gc() }
    assertNull(reference.get(), "settings DataStore holds the Application")
  }

  @Test
  fun `DataStore graph holds no Application reference`() {
    val store = applicationWithDir("graph").settingsDataStore()
    assertFalse(reachesApplication(store), "settings DataStore holds the Application")
  }

  private fun applicationWithDir(name: String): Application =
    DirApplication(tmpFolder.newFolder(name))

  private fun storeAndForgetApplication(): WeakReference<Application> {
    val app = applicationWithDir("collected")
    app.settingsDataStore()
    return WeakReference(app)
  }

  /** DataStore resolves its file from applicationContext, so both methods are overridden. */
  private class DirApplication(private val dir: File) : Application() {
    override fun getApplicationContext(): Context = this

    override fun getFilesDir(): File = dir
  }

  /** A captured Application would leak into the shared cache; inspect values deterministically. */
  private fun reachesApplication(root: Any): Boolean {
    val visited = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
    val pending = ArrayDeque<Any>()
    pending.add(root)
    while (pending.isNotEmpty()) {
      val value = pending.removeFirst()
      if (!visited.add(value)) continue
      if (value is Application) return true
      var type: Class<*> = value.javaClass
      while (type !== Any::class.java && !isPlatformClass(type)) {
        for (field in type.declaredFields) {
          if (Modifier.isStatic(field.modifiers) || field.type.isPrimitive) continue
          field.isAccessible = true
          val child = field.get(value)
          if (child != null) pending.add(child)
        }
        type = type.superclass ?: break
      }
    }
    return false
  }

  private fun isPlatformClass(type: Class<*>): Boolean =
    type.name.startsWith("java.") || type.name.startsWith("kotlin.")
}
