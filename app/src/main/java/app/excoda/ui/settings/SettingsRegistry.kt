package app.excoda.ui.settings

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRegistry @Inject constructor(sections: Set<@JvmSuppressWildcards SettingsSection>) {
    val sections: List<SettingsSection>

    init {
        val duplicates = sections.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "Duplicate settings section ids: $duplicates" }
        val orderClashes = sections.groupBy { it.order }.filterValues { it.size > 1 }.keys
        require(orderClashes.isEmpty()) { "Duplicate settings section orders: $orderClashes" }
        this.sections = sections.sortedBy { it.order }
    }
}
