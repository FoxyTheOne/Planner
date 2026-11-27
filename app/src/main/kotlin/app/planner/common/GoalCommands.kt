package app.planner.common

import app.planner.core.domain.goal.nextPosition
import app.planner.core.domain.model.Goal
import app.planner.core.domain.repository.IGoalRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Действия с целями, которые нужны не одному экрану: сейчас — создать цель.
 * Цель создают и на экране «Цели», и в окне «Добавить» (вкладка «Цель») — правило «куда встаёт
 * новая цель» должно быть одно, поэтому оно здесь, а не в каждой ViewModel.
 * Тот же подход, что у TaskCommands и MedicationCommands.
 */
@Singleton
class GoalCommands @Inject constructor(
    private val goals: IGoalRepository,
) {
    /**
     * Создать цель. Она встаёт в конец списка целей (nextPosition — после всех, что уже есть).
     * Возвращает id новой цели: экран сразу открывает её, чтобы записать этапы и шаги.
     */
    suspend fun create(goal: Goal): Long {
        val positions = goals.observeGoals().first().map { it.position }
        return goals.save(goal.copy(position = nextPosition(positions)))
    }
}
