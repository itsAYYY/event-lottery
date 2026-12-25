package io.github.itsayyy.eventlottery.organizing

/** Finds the mistakes in a form. Creating and changing an event have different rules for some of them. */
typealias FindProblems = (EventForm) -> Map<Field, DraftProblem>

/**
 * The form on the screen: what's filled in, which step is open and which mistakes show.
 *
 * A mistake shows once the organizer leaves the field or tries to go on, never while they're still typing.
 * One that already shows goes away as soon as it's fixed.
 */
data class FormState(
    val form: EventForm,
    val step: FormStep = FormStep.About,
    /** Every mistake in the form, also the ones that would be rude to show already. */
    val problems: Map<Field, DraftProblem> = emptyMap(),
    /** The fields where a mistake shows. */
    val checked: Set<Field> = emptySet(),
    /** A mistake the screen still has to scroll to. */
    val jumpTo: Field? = null,
) {
    val shownProblems: Map<Field, DraftProblem> get() = problems.filterKeys { it in checked }

    fun check(find: FindProblems) = copy(problems = find(form))

    fun change(field: Field, change: EventForm.() -> EventForm): FormState =
        copy(form = form.change(), checked = if (field in shownProblems) checked else checked - field)

    /** For the switches, which can't be wrong by themselves. */
    fun change(change: EventForm.() -> EventForm): FormState = copy(form = form.change())

    fun leave(field: Field): FormState {
        if (form.isEmpty(field)) return this
        // Moving one day can make another one wrong.
        val alsoAffected = when (field) {
            Field.Date -> listOf(Field.Closes)
            Field.Closes -> listOf(Field.Opens)
            Field.Spots -> listOf(Field.Limit)
            else -> emptyList()
        }
        return copy(checked = checked + field + alsoAffected.filterNot(form::isEmpty))
    }

    /** Opens the next step, unless something up to here is still wrong. */
    fun next(find: FindProblems): FormState =
        check(find).let { it.stoppedAtMistake(FormStep.entries.take(step.ordinal + 1)) ?: it.open(FormStep.entries[step.ordinal + 1]) }

    /** The step before this one, or null on the first, where going back means leaving. */
    fun back(): FormState? = if (step == FormStep.entries.first()) null else open(FormStep.entries[step.ordinal - 1])

    fun jumped() = copy(jumpTo = null)

    /** Opens the first of [steps] with a mistake and shows all of its mistakes, or null when there are none. */
    fun stoppedAtMistake(steps: List<FormStep> = FormStep.entries): FormState? {
        val first = problems.keys.filter { it.step in steps }.minOrNull() ?: return null
        return copy(step = first.step, checked = checked + Field.entries.filter { it.step == first.step }, jumpTo = first)
    }

    private fun open(step: FormStep) = copy(step = step, jumpTo = null)
}
