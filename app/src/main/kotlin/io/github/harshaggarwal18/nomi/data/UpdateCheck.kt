package io.github.harshaggarwal18.nomi.data

import io.github.harshaggarwal18.nomi.core.Fetcher
import io.github.harshaggarwal18.nomi.core.Updates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Asks GitHub for the latest full release. Runs only when you tap "Check for updates". */
class UpdateCheck(internal var fetcher: Fetcher = WebFetcher) {
    sealed interface Result {
        data class Newer(val release: Updates.Release) : Result
        data class UpToDate(val latest: String) : Result
        data object Failed : Result
    }

    suspend fun check(current: String): Result = withContext(Dispatchers.IO) {
        val reply = runCatching { fetcher.get(Updates.LATEST_API, 256 * 1024) }.getOrNull() ?: return@withContext Result.Failed
        val release = Updates.parseLatest(reply.bytes.decodeToString()) ?: return@withContext Result.Failed
        if (Updates.isNewer(release.version, current)) Result.Newer(release) else Result.UpToDate(release.version)
    }
}
