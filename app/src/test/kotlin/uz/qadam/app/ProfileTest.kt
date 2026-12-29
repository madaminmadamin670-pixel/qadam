package uz.qadam.app

import android.content.Intent
import android.net.Uri
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import uz.qadam.app.data.Units

/** Every dialog of the profile, and all ways out of an account. */
@RunWith(RobolectricTestRunner::class)
class ProfileTest : Walkthrough() {
    @Test
    fun `the day can be shared as a picture`() {
        history()
        open()
        waitFor(R.string.hour_by_hour)
        tap(R.string.share)
        waitUntil("the share dialog is asked for") { shadowOf(app).peekNextStartedActivity() != null }
        val send = shadowOf(app).nextStartedActivity.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals("image/png", send.type)
        assertEquals("uz.qadam.app.files", send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)!!.authority)
        File(app.cacheDir, "shared/qadam.png").copyTo(File(System.getProperty("screens")!!, "27-share.png"), overwrite = true)
    }

    @Test
    fun `settings, signing out and deleting the account`() {
        history()
        open()
        waitFor(R.string.hour_by_hour)
        tap(R.string.profile)
        val settings = app.graph.settings

        tap(R.string.change_name)
        shoot("40-name")
        type(R.string.name, "xon")
        tap(R.string.save)
        waitFor("Madinaxon")
        tap(R.string.height, scroll = true)
        shoot("41-height")
        tap(R.string.save)
        tap(R.string.weight, scroll = true)
        shoot("42-weight")
        tap(R.string.save)
        tap(R.string.reminder_time, scroll = true)
        shoot("43-time")
        tap(R.string.save)
        assertEquals(19 * 60, settings.now.remindAt)
        tap(R.string.language, scroll = true)
        shoot("44-language")
        dismiss()
        tap(R.string.theme, scroll = true)
        shoot("45-theme")
        dismiss()
        tap(R.string.units, scroll = true)
        shoot("46-units")
        tap(R.string.units_miles)
        assertEquals(Units.MILES, settings.now.units)

        tap(R.string.sign_out, scroll = true)
        shoot("47-sign-out")
        tap(R.string.sign_out)
        waitFor(R.string.welcome_title)
        assertNull(settings.now.owner)
        tap(R.string.sign_in)
        type(R.string.email, "madina@mail.uz")
        type(R.string.password, "parol12345")
        shoot("48-sign-in")
        tap(R.string.sign_in)
        waitFor(R.string.hour_by_hour)

        tap(R.string.profile)
        tap(R.string.delete_account, scroll = true)
        type(R.string.password, "parol")
        tap(R.string.delete_account)
        waitFor(R.string.problem_wrong)
        shoot("49-delete")
        type(R.string.password, "12345")
        tap(R.string.delete_account)
        waitFor(R.string.welcome_title)
        assertNull(settings.now.owner)
        tap(R.string.sign_in)
        type(R.string.email, "madina@mail.uz")
        type(R.string.password, "parol12345")
        tap(R.string.sign_in)
        waitFor(R.string.problem_wrong)
        shoot("50-no-such-account")
    }

    @Test
    fun `a guest is invited to make an account`() {
        history(email = null)
        open()
        waitFor(R.string.hour_by_hour)
        tap(R.string.profile)
        waitFor(R.string.guest_text_phone)
        shoot("51-guest")
        tap(R.string.create_account)
        waitFor(R.string.password_hint)
        shoot("52-guest-joins")
    }
}
