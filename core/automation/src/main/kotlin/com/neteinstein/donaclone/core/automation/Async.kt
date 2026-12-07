package com.neteinstein.donaclone.core.automation

import android.content.BroadcastReceiver
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import timber.log.Timber
import java.util.concurrent.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Suspends until a Play services [Task] finishes. Null for a task that succeeds with no value. */
internal suspend fun <T> Task<T>.await(): T? =
    suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { task ->
            when {
                task.isSuccessful -> continuation.resume(task.result)
                task.isCanceled -> continuation.cancel(CancellationException("Task was cancelled"))
                else -> continuation.resumeWithException(task.exception ?: IllegalStateException("Task failed"))
            }
        }
    }

/** Runs [block] off the main thread while keeping the broadcast alive until it's done, which
 * [BroadcastReceiver.goAsync] allows for a few seconds — plenty for a database read. */
internal fun BroadcastReceiver.runAsync(
    scope: CoroutineScope,
    block: suspend () -> Unit,
) {
    val pending = goAsync()
    scope.launch {
        try {
            block()
        } catch (e: Exception) {
            Timber.w(e, "App automation broadcast handling failed")
        } finally {
            pending.finish()
        }
    }
}
