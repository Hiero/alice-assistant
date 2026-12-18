package io.github.hiero.alice

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/** Keeps one Alice for every screen of the app, so there's one conversation, one connection and never two phone models
 * in memory. A minute after the last screen closes she lets go of all of it. */
class AliceApp : Application(), ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
    val alice: AliceViewModel
        get() = ViewModelProvider(viewModelStore, ViewModelProvider.AndroidViewModelFactory.getInstance(this))[AliceViewModel::class.java]

    private val handler = Handler(Looper.getMainLooper())
    private val letGo = Runnable { viewModelStore.clear() }
    private var alive = 0
    private var visible = 0

    fun created() { alive++; handler.removeCallbacks(letGo) }
    fun destroyed() { if (--alive == 0) handler.postDelayed(letGo, KEEP_MS) }
    fun started() { if (visible++ == 0) alice.setForeground(true) }
    fun stopped() { if (--visible == 0) alice.setForeground(false) }

    companion object {
        private const val KEEP_MS = 60_000L
        fun of(context: Context) = context.applicationContext as AliceApp
    }
}
