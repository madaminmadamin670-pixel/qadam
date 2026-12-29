package uz.qadam.core.account

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhoneAccountsTest {
    private var saved: String? = null
    private val accounts = PhoneAccounts({ saved }, { saved = it })

    private fun problem(block: () -> Unit) = assertFailsWith<CloudException> { block() }.problem

    @Test
    fun `an account survives a restart and keeps the password secret`() {
        val created = accounts.signUp(" Aziza ", "Aziza@Mail.uz ", "yetti-qadam")
        assertEquals("Aziza", created.name)
        assertFalse(saved!!.contains("yetti-qadam"))
        val again = PhoneAccounts({ saved }, { saved = it }).signIn("aziza@mail.uz", "yetti-qadam")
        assertEquals(created, again)
    }

    @Test
    fun `mistakes are told apart`() {
        accounts.signUp("A", "a@mail.uz", "12345678")
        assertEquals(Problem.EMAIL_TAKEN, problem { accounts.signUp("B", "A@mail.uz", "12345678") })
        assertEquals(Problem.WRONG_LOGIN, problem { accounts.signIn("a@mail.uz", "12345679") })
        assertEquals(Problem.WRONG_LOGIN, problem { accounts.signIn("b@mail.uz", "12345678") })
        assertEquals(Problem.WEAK_PASSWORD, problem { accounts.signUp("B", "b@mail.uz", "1234567") })
        assertEquals(Problem.BAD_EMAIL, problem { accounts.signUp("B", "b@mail", "12345678") })
        assertEquals(Problem.NOT_AVAILABLE, problem { accounts.sendPasswordReset("a@mail.uz", "uz") })
    }

    @Test
    fun `renaming keeps the login and deleting removes it`() {
        val session = accounts.rename(accounts.signUp("A", "a@mail.uz", "12345678"), "Botir")
        assertEquals("Botir", accounts.signIn("a@mail.uz", "12345678").name)
        accounts.delete(session)
        assertEquals(Problem.WRONG_LOGIN, problem { accounts.signIn("a@mail.uz", "12345678") })
    }

    @Test
    fun `email check accepts real addresses only`() {
        for (good in listOf("a@b.uz", " ism.familiya+qadam@mail.example.com ")) assertTrue(Credentials.isEmail(good), good)
        for (bad in listOf("", "a", "a@b", "a b@c.uz", "a@@b.uz", "a@b.", "a@b.u")) assertFalse(Credentials.isEmail(bad), bad)
    }
}
