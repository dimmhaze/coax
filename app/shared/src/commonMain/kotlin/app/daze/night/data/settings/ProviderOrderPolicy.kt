package app.daze.night.data.settings

/** Pure ordering rules for provider lists shared by Desktop and Android. */
object ProviderOrderPolicy {

    /**
     * Keeps known saved entries in their chosen order, drops providers that disappeared, and adds
     * newly available providers in their declared default order.
     */
    fun normalize(
        savedOrder: List<String>?,
        availableIds: List<String>,
        defaultOrder: List<String>,
    ): List<String> {
        val available = availableIds.distinct()
        val availableSet = available.toSet()
        val defaults = (defaultOrder + available).filter { it in availableSet }.distinct()
        val saved = savedOrder.orEmpty().filter { it in availableSet }.distinct()
        val savedSet = saved.toSet()
        return saved + defaults.filterNot { it in savedSet }
    }

    /** Reorders one row without changing the list when either index is invalid. */
    fun move(order: List<String>, fromIndex: Int, toIndex: Int): List<String> {
        if (fromIndex !in order.indices || toIndex !in order.indices || fromIndex == toIndex) return order
        return order.toMutableList().apply {
            add(toIndex, removeAt(fromIndex))
        }
    }

    /** Returns enabled providers in their saved priority order. */
    fun enabledInOrder(order: List<String>, enabledIds: Set<String>): List<String> =
        order.distinct().filter { it in enabledIds }

    /**
     * Applies a temporary first-provider override to the effective list. The source list is never
     * mutated, so removing the override restores the saved order exactly.
     */
    fun withFirstOverride(order: List<String>, preferredId: String, enabledIds: Set<String>): List<String> {
        val enabled = enabledInOrder(order, enabledIds)
        if (preferredId !in enabled) return enabled
        return listOf(preferredId) + enabled.filterNot { it == preferredId }
    }
}
