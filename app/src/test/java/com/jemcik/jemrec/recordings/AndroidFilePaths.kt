package com.jemcik.jemrec.recordings

import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.util.reflector.Direct
import org.robolectric.util.reflector.ForType
import org.robolectric.util.reflector.Reflector.reflector
import java.io.File

private const val STRATEGY = "androidx.core.content.FileProvider\$SimplePathStrategy"

/** Robolectric uses host files. AndroidX 1.19 checks canonical paths against
 *  root + '/' even on Windows. Give the original check Android separators
 *  while leaving the actual paths intact for the host's file operations. */
@Implements(className = STRATEGY, isInAndroidSdk = false)
class AndroidFilePaths {
    @RealObject private lateinit var strategy: Any

    @ForType(className = STRATEGY)
    interface Original {
        @Direct fun belongsToRoot(path: String, root: String): Boolean
    }

    @Implementation
    fun belongsToRoot(path: String, root: String): Boolean =
        reflector(Original::class.java, strategy).belongsToRoot(
            path.replace(File.separatorChar, '/'), root.replace(File.separatorChar, '/'),
        )
}
