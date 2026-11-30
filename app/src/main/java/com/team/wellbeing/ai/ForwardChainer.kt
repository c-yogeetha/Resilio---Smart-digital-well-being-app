package com.team.wellbeing.ai

/**
 * Forward chaining: keep firing any rule whose conditions are all known facts and whose conclusion
 * is not yet known, until a full pass adds nothing. Rule order therefore does not matter.
 */
internal fun forwardChain(
    facts: MutableSet<Fact>, rules: List<Rule>, input: AdviceInput, trace: MutableList<String>
) {
    var changed = true
    while (changed) {
        changed = false
        for (r in rules) {
            if (r.then !in facts && facts.containsAll(r.ifAll)) {
                facts += r.then
                trace += "RULE ${r.id} fired: IF ${r.ifAll.joinToString(" AND ") { it.name }} THEN ${r.then.name}  [${r.evidence(input)}]"
                changed = true
            }
        }
    }
}
