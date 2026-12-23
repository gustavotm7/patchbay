package dev.patchbay.core.lock

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The owner's [LockAfter], kept in the encrypted settings and applied to [lock]. Shared by both shells. */
public class LockPreference(private val lock: AppLock, saved: String?, private val save: (String) -> Unit) {
    private val _choice = MutableStateFlow(LockAfter.fromName(saved))
    public val choice: StateFlow<LockAfter> = _choice.asStateFlow()

    init { lock.use(_choice.value) }

    public fun choose(choice: LockAfter) {
        _choice.value = choice
        lock.use(choice)
        save(choice.name)
    }
}
