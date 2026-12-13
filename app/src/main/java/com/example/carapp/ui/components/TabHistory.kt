package com.example.carapp.ui.components

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable

/** Revisiting a tab pops back to it, keeping the trail bounded by the number of tabs. */
internal class TabHistory<T : Enum<T>>(initial: List<T>) {
    var trail by mutableStateOf(initial)
        private set
    val current get() = trail.last()
    val previous get() = trail.getOrNull(trail.lastIndex - 1)

    fun select(tab: T) {
        val index = trail.indexOf(tab)
        trail = if (index < 0) trail + tab else trail.take(index + 1)
    }

    fun back(exit: () -> Unit) {
        if (previous == null) exit() else trail = trail.dropLast(1)
    }
}

@Composable
internal inline fun <reified T : Enum<T>> rememberTabHistory(id: String, first: T): TabHistory<T> =
    rememberSaveable(id, saver = listSaver(
        save = { history: TabHistory<T> -> history.trail.map { it.name } },
        restore = { names -> TabHistory(names.map { enumValueOf<T>(it) }) }
    )) { TabHistory(listOf(first)) }
