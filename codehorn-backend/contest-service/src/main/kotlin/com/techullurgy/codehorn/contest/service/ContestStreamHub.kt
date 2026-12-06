package com.techullurgy.codehorn.contest.service

import jakarta.annotation.PreDestroy
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

data class StreamEvent(val name: String, val data: Any)

/**
 * Holds the open SSE connections of every contest. A connection also doubles as "presence":
 * a registered user with an open connection counts as attending.
 *
 * Publishing runs on a single worker so events reach clients in the order they were produced
 * and slow clients never block the request thread that triggered the update.
 */
@Component
class ContestStreamHub(private val dispatcher: Executor) {

    constructor() : this(Executors.newSingleThreadExecutor { r -> Thread(r, "contest-stream").apply { isDaemon = true } })

    private class Subscriber(val userId: String?, val emitter: SseEmitter)

    private val subscribers = ConcurrentHashMap<String, CopyOnWriteArrayList<Subscriber>>()

    fun subscribe(contestId: String, userId: String?, initial: (String?) -> List<StreamEvent>): SseEmitter {
        val emitter = SseEmitter(STREAM_TIMEOUT_MILLIS)
        val subscriber = Subscriber(userId, emitter)
        val remove = { subscribers[contestId]?.remove(subscriber); Unit }
        emitter.onCompletion(remove)
        emitter.onTimeout { emitter.complete() }
        emitter.onError { remove() }

        subscribers.computeIfAbsent(contestId) { CopyOnWriteArrayList() }.add(subscriber)
        dispatcher.execute { initial(userId).forEach { send(contestId, subscriber, it) } }
        return emitter
    }

    /** Sends events produced per subscriber (so each user can get their own `me` row). */
    fun publish(contestId: String, eventsFor: (String?) -> List<StreamEvent>) {
        val current = subscribers[contestId] ?: return
        if (current.isEmpty()) return
        dispatcher.execute {
            current.forEach { sub -> eventsFor(sub.userId).forEach { send(contestId, sub, it) } }
        }
    }

    fun connectedUserIds(contestId: String): Set<String> =
        subscribers[contestId]?.mapNotNull { it.userId }?.toSet() ?: emptySet()

    fun contestsWithSubscribers(): Set<String> =
        subscribers.filterValues { it.isNotEmpty() }.keys

    private fun send(contestId: String, sub: Subscriber, event: StreamEvent) {
        try {
            sub.emitter.send(SseEmitter.event().name(event.name).data(event.data, MediaType.APPLICATION_JSON))
        } catch (_: Exception) {
            subscribers[contestId]?.remove(sub)
            runCatching { sub.emitter.complete() }
        }
    }

    @PreDestroy
    fun shutdown() {
        (dispatcher as? ExecutorService)?.shutdownNow()
    }

    companion object {
        const val STREAM_TIMEOUT_MILLIS = 60 * 60 * 1000L
    }
}
