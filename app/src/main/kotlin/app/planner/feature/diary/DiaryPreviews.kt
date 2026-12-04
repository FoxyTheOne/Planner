package app.planner.feature.diary

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import app.planner.core.designsystem.preview.PlannerScreenPreviews
import app.planner.core.designsystem.theme.PlannerTheme
import app.planner.core.domain.model.Emotion
import app.planner.core.domain.model.Energy
import app.planner.core.domain.model.Mood
import app.planner.preview.SampleData

/*
 * Превью страницы дня в дневнике. Откройте файл в Android Studio и включите вид «Split».
 */

/** Вечер: настроение и силы отмечены, на вопрос ответили, добавили второй, выбраны два слова. */
@PlannerScreenPreviews
@Composable
private fun DiaryDayPreview() {
    val today = SampleData.today
    PlannerTheme {
        DiaryDayContent(
            state = DiaryDayUiState(
                draft = DiaryDraft(
                    date = today,
                    mood = Mood.GOOD,
                    energy = Energy.NORMAL,
                    emotions = setOf(Emotion.CALM, Emotion.TIRED),
                    questions = listOf(
                        PageQuestion("good_small", "Чай с мамой на кухне"),
                        PageQuestion("tomorrow_one"),
                    ),
                    notes = "Длинный день, но спокойный.",
                ),
                today = today,
                hasMoreQuestions = true,
                loaded = true,
            ),
            contentPadding = PaddingValues(),
            onShowDay = {},
            onMood = {},
            onEnergy = {},
            onEmotion = {},
            onAnswer = { _, _ -> },
            onRefreshQuestion = {},
            onAddQuestion = {},
            onNotes = {},
        )
    }
}

/** Ночь, час ночи: открыта вчерашняя пустая запись, сверху — «Перейти на сегодня». */
@PlannerScreenPreviews
@Composable
private fun DiaryNightPreview() {
    val today = SampleData.today
    PlannerTheme {
        DiaryDayContent(
            state = DiaryDayUiState(
                draft = DiaryDraft(date = today.minusDays(1), questions = listOf(PageQuestion("state_word"))),
                today = today,
                night = true,
                hasMoreQuestions = true,
                loaded = true,
            ),
            contentPadding = PaddingValues(),
            onShowDay = {},
            onMood = {},
            onEnergy = {},
            onEmotion = {},
            onAnswer = { _, _ -> },
            onRefreshQuestion = {},
            onAddQuestion = {},
            onNotes = {},
        )
    }
}
