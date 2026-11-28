package com.mannaggia.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Invocation formulas: variants of "Mannaggia San X!", chosen in Options (or one at random
 * among those available) and unlocked by trophies. Written by the author; `{santo}` is the
 * full name with its title. Choices: `{maschile|femminile}` by gender; `{m|f|plurale}` and
 * `{m|f|plurale maschile|plurale femminile}` also by number (a plural with two forms follows the
 * gender); `[singolare|plurale]` by number alone. The plural saints (couples and groups, titled
 * "Santi"/"Sante", see [plurale]) read the plural forms.
 * The special cards (S1–S7) keep their own invocation (see Mannaggia.phraseOf).
 */
object Formule {

    data class Formula(val id: String, val testo: String)

    const val PREDEFINITA = "mannaggia"
    const val A_CASO = "caso"

    val TUTTE = listOf(
        Formula(PREDEFINITA, "Mannaggia {santo}!"),
        Formula("guai", "{Stramaledetto|Stramaledetta|Stramaledetti|Stramaledette} {santo}, solo guai!"),
        Formula("fatti", "Ma non [potevi|potevate] [farti i cazzi tuoi|farvi i cazzi vostri], {santo}?"),
        Formula("pelle", "Accidenti alla Pelle {di|di|dei|delle} {santo}!"),   // «Pelle» stays singular: a collective invocation
        Formula("pentecoste", "Mannaggia la Pentecoste e [te|voi], {santo}!"),
        Formula("sandali", "Mannaggia i sandali {di|di|dei|delle} {santo}!"),
        Formula("bestiario", "{Maledetto quel tardigrado|Maledetta quella scolopendra|Maledetti quei tardigradi|Maledette quelle scolopendre} {di|di|dei|delle} {santo}!"),
        Formula("iconoclastia", "[Eclissati|Eclissatevi] {santo}, e che l'iconoclastia [ti si porti|vi si porti] via!"),
        Formula("penitenziagite", "Penitenziagite, {santo}!"),
    )

    /** `{a|b}`, `{a|b|c}`, `{a|b|c|d}`: by gender, and for 3-4 forms also by number. */
    private val SCELTA = Regex("""\{([^{}]*\|[^{}]*)\}""")

    /** `[singolare|plurale]`: by number alone. */
    private val NUMERO = Regex("""\[([^\[\]|]*)\|([^\[\]|]*)\]""")

    /** [testo] with the choices made for the saint (female / plural) and its name in place. */
    fun componi(testo: String, saint: String, female: Boolean, plural: Boolean = false): String {
        val scelte = SCELTA.replace(testo) { m ->
            val forme = m.groupValues[1].split('|')
            forme[when {
                !plural || forme.size < 3 -> if (female) 1 else 0
                forme.size == 3 -> 2
                else -> if (female) 3 else 2
            }]
        }
        return NUMERO.replace(scelte) { m -> m.groupValues[if (plural) 2 else 1] }.replace("{santo}", saint)
    }

    /** Couples and groups ("Santi Fermo e Rustico", "Sante Basilissa e Anastasia"): the plural forms. */
    fun plurale(saint: String) = saint.startsWith("Santi ") || saint.startsWith("Sante ")

    /** Shown in Options: the formula with a sample saint. */
    fun esempio(f: Formula) = componi(f.testo, "San X", female = false)

    /** The default formula always; the others once their trophy is won (all of them in debug builds). */
    fun disponibile(context: Context, id: String): Boolean =
        id == PREDEFINITA || BuildConfig.DEBUG || Trofei.TUTTI.any {
            it.ricompensa.tipo == Trofei.Tipo.FORMULA && it.ricompensa.valore == id && Trofei.isUnlocked(context, it.id)
        }

    /** The phrase for [saint] with the formula chosen in Options (or a random available one). */
    suspend fun frase(context: Context, saint: String): String {
        val scelta = Prefs.formula(context)
        val formula = if (scelta == A_CASO) TUTTE.filter { disponibile(context, it.id) }.random()
        else TUTTE.firstOrNull { it.id == scelta && disponibile(context, it.id) } ?: TUTTE.first()
        return componi(formula.testo, saint, female(context, saint), plurale(saint))
    }

    @Volatile
    private var sante: Set<String>? = null

    /** Santa/Beata by title; "Sant'" hides the gender, so those come from avatar/sante.txt (Wikidata). */
    suspend fun female(context: Context, saint: String): Boolean {
        if (saint.startsWith("Santa ") || saint.startsWith("Sante ") || saint.startsWith("Beata ")) return true
        if (!saint.startsWith("Sant'")) return false
        val set = sante ?: withContext(Dispatchers.IO) {
            runCatching {
                context.applicationContext.assets.open("avatar/sante.txt").bufferedReader(Charsets.UTF_8)
                    .useLines { lines -> lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toSet() }
            }.getOrDefault(emptySet())
        }.also { sante = it }
        return saint in set
    }
}
