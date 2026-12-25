package com.stash.core.data.source

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.Cache
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where the open catalogues' answers are kept ([SourceHttp]): one folder of the app's own cache, which Android and the
 * user can empty at any time. What an answer was used for (a cover, a family, a biography) is stored elsewhere and doesn't
 * go with it.
 */
@Singleton
class SourceCache internal constructor(folder: File?) {
    @Inject constructor(@ApplicationContext context: Context) : this(File(context.cacheDir, FOLDER))

    /** Null in tests that keep nothing. */
    val cache: Cache? = folder?.let { Cache(it, MAX_BYTES) }

    companion object {
        private const val FOLDER = "catalogue_answers"
        private const val MAX_BYTES = 20L * 1024 * 1024
    }
}
