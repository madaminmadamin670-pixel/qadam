package uz.qadam.app.ui.start

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import uz.qadam.app.Graph
import uz.qadam.app.res.Res
import uz.qadam.core.account.CloudException
import uz.qadam.core.account.Credentials
import uz.qadam.core.account.Problem

enum class Door { WELCOME, SIGN_UP, SIGN_IN, RESET }

/** What the person has typed lives here and not in the saved state, so a password never reaches the disk. */
class EntryModel(private val graph: Graph) : ViewModel() {
    private val people = graph.people
    val online: Boolean get() = people.online
    val guests: Boolean get() = graph.setup.guests

    var door by mutableStateOf(Door.WELCOME)
        private set
    val name = TextFieldState()
    val email = TextFieldState()
    val password = TextFieldState()
    var busy by mutableStateOf(false)
        private set

    /** Shown above the button; the fields have their own. */
    var problem by mutableStateOf<Int?>(null)
        private set
    var sentTo by mutableStateOf<String?>(null)
        private set
    private var checked by mutableStateOf(false)

    val nameProblem: Int? get() = Res.string.name_missing.takeIf { checked && name.text.isBlank() }
    val emailProblem: Int? get() = Res.string.email_wrong.takeIf { checked && !Credentials.isEmail(email.text.toString()) }
    val passwordProblem: Int?
        get() = when {
            !checked -> null
            door == Door.SIGN_UP && password.text.length < Credentials.MIN_PASSWORD -> Res.string.password_short
            password.text.isEmpty() -> Res.string.password_missing
            else -> null
        }

    fun open(door: Door) {
        this.door = door
        problem = null
        sentTo = null
        checked = false
        password.clearText()
    }

    fun submit(onDone: () -> Unit = {}) {
        checked = true
        val ready = emailProblem == null &&
            (door == Door.RESET || passwordProblem == null) &&
            (door != Door.SIGN_UP || nameProblem == null)
        if (!ready) return
        val door = door
        val address = email.text.trim().toString()
        val secret = password.text.toString()
        run {
            when (door) {
                Door.SIGN_UP -> people.signUp(name.text.trim().toString(), address, secret)
                Door.SIGN_IN -> people.signIn(address, secret)
                Door.RESET -> {
                    people.sendPasswordReset(address, graph.device.lang.tag)
                    sentTo = address
                }
                Door.WELCOME -> Unit
            }
            if (door != Door.RESET) {
                onDone()
                // The next person on this phone finds empty fields.
                name.clearText()
                email.clearText()
                open(Door.WELCOME)
            }
        }
    }

    fun google(ask: suspend () -> String?) = run { ask()?.let { people.signInWithGoogle(it) } }

    fun guest() = run { people.continueAsGuest() }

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
                graph.device.report("sign in", e)
                problem = Res.string.problem_server
            } finally {
                busy = false
            }
        }
    }
}

val Problem.text: Int
    get() = when (this) {
        Problem.NETWORK -> Res.string.problem_network
        Problem.BAD_EMAIL -> Res.string.email_wrong
        Problem.WEAK_PASSWORD -> Res.string.password_short
        Problem.EMAIL_TAKEN -> Res.string.problem_taken
        Problem.WRONG_LOGIN -> Res.string.problem_wrong
        Problem.TOO_MANY_TRIES -> Res.string.problem_many
        Problem.DISABLED -> Res.string.problem_disabled
        Problem.EXPIRED -> Res.string.problem_expired
        Problem.NOT_AVAILABLE -> Res.string.problem_unavailable
        Problem.SERVER -> Res.string.problem_server
    }
