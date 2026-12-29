package uz.qadam.app.ui.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import uz.qadam.app.Graph
import uz.qadam.app.res.Res
import uz.qadam.app.ui.start.text
import uz.qadam.core.account.CloudException

/** Leaving: signing out and deleting everything. */
class ProfileModel(private val graph: Graph) : ViewModel() {
    private val people = graph.people

    var busy by mutableStateOf(false)
        private set

    var problem by mutableStateOf<Int?>(null)

    fun signOut() = run { people.signOut() }

    fun delete(password: String?) = run { people.deleteAccount(password, null) }

    fun deleteWithGoogle(ask: suspend () -> String?) = run { ask()?.let { people.deleteAccount(null, it) } }

    private fun run(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        problem = null
        viewModelScope.launch {
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: CloudException) {
                problem = e.problem.text
            } catch (e: Exception) {
                graph.device.report("leave", e)
                problem = Res.string.problem_server
            } finally {
                busy = false
            }
        }
    }
}
