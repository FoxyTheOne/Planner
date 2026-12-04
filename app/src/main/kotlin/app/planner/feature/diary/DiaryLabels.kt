package app.planner.feature.diary

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.planner.R
import app.planner.core.domain.model.Emotion
import app.planner.core.domain.model.Energy
import app.planner.core.domain.model.Mood

/*
 * Подписи и цвета дневника: настроение, силы, слова-эмоции.
 * Отдельным файлом — ими будут пользоваться и страница дня, и лента, и график.
 *
 * `when` без else: если в Mood / Energy / Emotion появится новый вариант, Kotlin не соберёт
 * приложение, пока ему не дадут подпись, — забыть невозможно.
 */

@StringRes
fun Mood.labelRes(): Int = when (this) {
    Mood.HARD -> R.string.diary_mood_hard
    Mood.LOW -> R.string.diary_mood_low
    Mood.EVEN -> R.string.diary_mood_even
    Mood.GOOD -> R.string.diary_mood_good
    Mood.GREAT -> R.string.diary_mood_great
}

@StringRes
fun Energy.labelRes(): Int = when (this) {
    Energy.LOW -> R.string.diary_energy_low
    Energy.NORMAL -> R.string.diary_energy_normal
    Energy.HIGH -> R.string.diary_energy_high
}

@StringRes
fun Emotion.labelRes(): Int = when (this) {
    Emotion.CALM -> R.string.diary_emotion_calm
    Emotion.JOY -> R.string.diary_emotion_joy
    Emotion.GRATITUDE -> R.string.diary_emotion_gratitude
    Emotion.INTEREST -> R.string.diary_emotion_interest
    Emotion.PRIDE -> R.string.diary_emotion_pride
    Emotion.TENDERNESS -> R.string.diary_emotion_tenderness
    Emotion.HOPE -> R.string.diary_emotion_hope
    Emotion.RELIEF -> R.string.diary_emotion_relief
    Emotion.TIRED -> R.string.diary_emotion_tired
    Emotion.ANXIOUS -> R.string.diary_emotion_anxious
    Emotion.SAD -> R.string.diary_emotion_sad
    Emotion.IRRITATED -> R.string.diary_emotion_irritated
    Emotion.LONELY -> R.string.diary_emotion_lonely
    Emotion.CONFUSED -> R.string.diary_emotion_confused
    Emotion.BORED -> R.string.diary_emotion_bored
    Emotion.OVERWHELMED -> R.string.diary_emotion_overwhelmed
}

/**
 * Цвет кружка настроения: все — одного цвета приложения, от бледного («тяжело») к насыщенному
 * («отлично»). Без красного и без «светофора»: трудный день — просто светлее, а не «плохой».
 *
 * alpha — прозрачность: 0.2 — едва заметно, 1 — цвет как есть. Бумага просвечивает сквозь
 * прозрачный цвет, поэтому оттенки получаются мягкими и в светлой, и в тёмной теме.
 */
@Composable
fun moodColor(mood: Mood): Color {
    val alpha = when (mood) {
        Mood.HARD -> 0.2f
        Mood.LOW -> 0.38f
        Mood.EVEN -> 0.56f
        Mood.GOOD -> 0.76f
        Mood.GREAT -> 1f
    }
    return MaterialTheme.colorScheme.primary.copy(alpha = alpha)
}
