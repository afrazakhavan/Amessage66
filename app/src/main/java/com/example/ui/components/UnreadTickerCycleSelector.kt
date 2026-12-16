package com.example.ui.components

import com.example.data.local.SmsEntity
import kotlin.random.Random

object UnreadTickerCycleSelector {

    data class CycleSelection(
        val selected: SmsEntity?,
        val nextShownIds: Set<String>
    )

    fun pickNext(
        unreadMessages: List<SmsEntity>,
        shownIdsInCycle: Set<String>,
        currentId: String?,
        random: Random = Random.Default
    ): CycleSelection {
        if (unreadMessages.isEmpty()) {
            return CycleSelection(selected = null, nextShownIds = emptySet())
        }
        val activeIds = unreadMessages.mapTo(HashSet()) { it.id }
        val activeShown = shownIdsInCycle.filterTo(HashSet()) { it in activeIds }
        val unshown = unreadMessages.filter { it.id !in activeShown }

        val pool = if (unshown.isNotEmpty()) {
            unshown
        } else if (unreadMessages.size > 1 && currentId != null) {
            unreadMessages.filter { it.id != currentId }
        } else {
            unreadMessages
        }

        val picked = pool[random.nextInt(pool.size)]
        val nextShown = if (unshown.isNotEmpty()) {
            activeShown + picked.id
        } else {
            setOf(picked.id)
        }
        return CycleSelection(selected = picked, nextShownIds = nextShown)
    }
}
