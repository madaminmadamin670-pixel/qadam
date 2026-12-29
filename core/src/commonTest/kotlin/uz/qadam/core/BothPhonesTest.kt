package uz.qadam.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZoneContext
import uz.qadam.core.account.CloudException
import uz.qadam.core.account.PhoneAccounts
import uz.qadam.core.account.Problem
import uz.qadam.core.account.encodeQuery
import uz.qadam.core.account.randomBytes
import uz.qadam.core.account.sameBytes
import uz.qadam.core.account.stretch
import uz.qadam.core.time.toMs

/** Parts that Android and the iPhone do in different ways. Runs on both: `:core:jvmTest` and, on a Mac, `:core:iosSimulatorArm64Test`. */
class BothPhonesTest {
    private fun hex(bytes: ByteArray) = bytes.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    @Test
    fun passwordsAreStretchedTheSameWay() {
        val key = stretch("password", "salt".encodeToByteArray(), 4096)
        assertEquals("c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a", hex(key))
        assertEquals(hex(stretch("пароль", "salt".encodeToByteArray(), 10)), hex(stretch("пароль", "salt".encodeToByteArray(), 10)))
        assertEquals(true, sameBytes(key, key.copyOf()))
        assertEquals(false, sameBytes(key, ByteArray(32)))
        assertNotEquals(hex(randomBytes(16)), hex(randomBytes(16)))
    }

    @Test
    fun accountsOfThisPhone() {
        var saved: String? = null
        val accounts = PhoneAccounts({ saved }, { saved = it })
        val madina = accounts.signUp("Madina", "Madina@mail.uz", "parol12345")
        assertEquals(madina, accounts.signIn(" madina@mail.uz", "parol12345"))
        assertEquals(Problem.WRONG_LOGIN, assertFailsWith<CloudException> { accounts.signIn("madina@mail.uz", "parol1234") }.problem)
        assertEquals("Lola", accounts.rename(madina, "Lola").name)
        accounts.delete(madina)
        assertEquals(Problem.WRONG_LOGIN, assertFailsWith<CloudException> { accounts.signIn("madina@mail.uz", "parol12345") }.problem)
    }

    @Test
    fun valuesInAnAddress() = assertEquals("a%20b%26c%3D%D0%AF%2F-._~", encodeQuery("a b&c=Я/-._~"))

    @Test
    fun stepsFallIntoTheHoursOfTheWallClock() {
        // Half an hour off the full hours of the world: the hour on the wall counts.
        val delhi = TimeZoneContext.System.get("Asia/Kolkata")
        val end = LocalDateTime(2026, 12, 27, 9, 30).toMs(delhi)
        val day = LocalDate(2026, 12, 27)
        assertEquals(listOf(day to 8, day to 9), StepMath.spread(200, end, 3_600_000, delhi).map { it.date to it.hour })
    }
}
