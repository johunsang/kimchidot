package com.kekestudio.kimchi

import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/** A command can plan and read independently. It reserves the shared phone UI on first use. */
internal class CommandSession(private val stopped: () -> Boolean = { false }) {
    companion object {
        private val phone = Semaphore(1, true)
        private val current = ThreadLocal<CommandSession>()
        fun requirePhone() { current.get()?.acquire() }
        val onPhone get() = current.get()?.ownsPhone == true
        val bound get() = current.get()
    }

    @Volatile var ownsPhone = false
        private set
    var publishAllowance = 0

    fun tryAcquire(): Boolean {
        if (!ownsPhone && !stopped()) ownsPhone = phone.tryAcquire(0, TimeUnit.MILLISECONDS)
        return ownsPhone
    }

    fun acquire() {
        while (!ownsPhone) {
            if (stopped()) throw InterruptedException("Command stopped")
            ownsPhone = phone.tryAcquire(200, TimeUnit.MILLISECONDS)
        }
        if (stopped()) throw InterruptedException("Command stopped")
    }

    fun <T> run(block: () -> T): T {
        current.set(this)
        try { return block() } finally { current.remove() }
    }

    fun release() {
        if (ownsPhone) {
            ownsPhone = false
            phone.release()
        }
    }
}
