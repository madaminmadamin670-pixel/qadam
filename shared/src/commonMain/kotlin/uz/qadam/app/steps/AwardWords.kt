package uz.qadam.app.steps

import uz.qadam.app.lang.Words
import uz.qadam.app.res.Res
import uz.qadam.core.Award
import uz.qadam.core.AwardRow

/** What the person did for this tile, "10 000 steps in a day". */
fun awardName(words: Words, award: Award): String {
    val texts = words.texts
    val n = award.target
    return when (award.row) {
        AwardRow.DAY -> texts.string(Res.string.award_day, words.count(n))
        AwardRow.STREAK -> texts.plural(Res.plurals.award_streak, n, n)
        AwardRow.TOTAL -> texts.string(Res.string.award_total, words.count(n))
        AwardRow.WALK -> when (award) {
            Award.WALKS_1 -> texts.string(Res.string.award_first_walk)
            Award.WALK_HOUR -> texts.string(Res.string.award_walk_hour)
            else -> texts.plural(Res.plurals.award_walks, n, n)
        }
        AwardRow.MOMENT -> texts.string(
            when (award) {
                Award.EARLY -> Res.string.award_early
                Award.EVENING -> Res.string.award_evening
                Award.WINNER -> Res.string.award_winner
                else -> Res.string.award_double
            },
        )
        AwardRow.DISTANCE -> texts.string(Res.string.award_km, words.count(n))
    }
}
