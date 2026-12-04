package io.legado.app.data.repository

import io.legado.app.constant.AppLog
import io.legado.app.domain.gateway.SourceHealthGateway
import io.legado.app.domain.model.SourceHealthFailure
import io.legado.app.domain.model.SourceHealthFailureClassifier
import io.legado.app.domain.model.SourceHealthStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach

class SourceHealthRecorder(
    private val gateway: SourceHealthGateway,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000L },
) {

    suspend fun <T> record(
        sourceUrl: String,
        sourceName: String,
        stage: SourceHealthStage,
        block: suspend () -> T,
    ): T {
        val startTime = clock()
        return try {
            block().also {
                recordResult(sourceUrl, sourceName, stage, clock() - startTime, SourceHealthFailure.NONE)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            recordResult(
                sourceUrl,
                sourceName,
                stage,
                clock() - startTime,
                SourceHealthFailureClassifier.classify(throwable),
            )
            throw throwable
        }
    }

    suspend fun <T> recordFlow(
        sourceUrl: String,
        sourceName: String,
        stage: SourceHealthStage,
        block: suspend () -> Flow<T>,
    ): Flow<T> {
        val startTime = clock()
        var emitted = false
        return block()
            .onEach { emitted = true }
            .onCompletion { cause ->
                when {
                    cause == null -> recordResult(
                        sourceUrl,
                        sourceName,
                        stage,
                        clock() - startTime,
                        SourceHealthFailure.NONE,
                    )
                    cause is CancellationException && emitted -> recordResult(
                        sourceUrl,
                        sourceName,
                        stage,
                        clock() - startTime,
                        SourceHealthFailure.NONE,
                    )
                    cause !is CancellationException -> recordResult(
                        sourceUrl,
                        sourceName,
                        stage,
                        clock() - startTime,
                        SourceHealthFailureClassifier.classify(cause),
                    )
                }
            }
    }

    private suspend fun recordResult(
        sourceUrl: String,
        sourceName: String,
        stage: SourceHealthStage,
        durationMillis: Long,
        failure: SourceHealthFailure,
    ) {
        try {
            gateway.record(
                sourceUrl = sourceUrl,
                sourceName = sourceName,
                stage = stage,
                durationMillis = durationMillis,
                failure = failure,
                attemptTime = clock(),
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            AppLog.put(
                "记录书源健康状态失败 source=$sourceUrl stage=$stage\n${throwable.localizedMessage}",
                throwable,
            )
        }
    }
}
