package com.pennywiseai.tracker.presentation.split

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.repository.LoanRepository
import com.pennywiseai.tracker.data.repository.PeopleGroup
import com.pennywiseai.tracker.data.repository.PeopleGroupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import javax.inject.Inject

/** What is open between you and one member, per currency, across every bill. */
data class MemberBalance(
    val personId: Long,
    val name: String,
    val owesYou: Map<String, BigDecimal>,
    val youOwe: Map<String, BigDecimal>,
)

/** A group's bill: what others owe you for it ([lent]), or what you owe. */
data class GroupBill(val transaction: TransactionEntity, val amount: BigDecimal, val lent: Boolean)

data class PeopleGroupDetail(val group: PeopleGroup, val balances: List<MemberBalance>, val bills: List<GroupBill>)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PeopleGroupsViewModel @Inject constructor(
    private val repository: PeopleGroupRepository,
    private val loans: LoanRepository,
) : ViewModel() {
    /** Null until loaded. */
    val groups: StateFlow<List<PeopleGroup>?> = repository.groups
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val knownNames: StateFlow<List<String>> = repository.knownNames
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val openId = MutableStateFlow<Long?>(null)

    fun open(id: Long) {
        openId.value = id
    }

    val detail: StateFlow<PeopleGroupDetail?> = combine(openId, repository.groups) { id, all -> all.find { it.id == id } }
        .flatMapLatest { group ->
            if (group == null) return@flatMapLatest flowOf(null)
            combine(
                balances(group),
                repository.observeShares(group.id),
                repository.observeBorrowed(group.id),
            ) { balances, shares, borrowed ->
                val lent = shares.groupBy { it.transaction.id }.values.map { rows ->
                    // One bill has one currency, so its shares can be added.
                    GroupBill(rows.first().transaction, rows.fold(BigDecimal.ZERO) { sum, r -> sum + r.amount }, lent = true)
                }
                val owed = borrowed.map { GroupBill(it.transaction, it.amount, lent = false) }
                PeopleGroupDetail(group, balances, (lent + owed).sortedByDescending { it.transaction.dateTime })
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun balances(group: PeopleGroup): Flow<List<MemberBalance>> {
        if (group.members.isEmpty()) return flowOf(emptyList())
        val each = group.members.map { person ->
            loans.observePersonSummary(person.id, person.name).map { s ->
                MemberBalance(person.id, person.name, s.lentByCurrency, s.borrowedByCurrency)
            }
        }
        return combine(each) { it.toList() }
    }

    fun save(id: Long?, name: String, members: List<String>, onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.save(id, name, members.map { loans.ensurePerson(it).id })
            onSaved()
        }
    }

    fun delete(id: Long, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.delete(id)
            onDeleted()
        }
    }
}
