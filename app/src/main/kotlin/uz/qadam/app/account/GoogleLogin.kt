package uz.qadam.app.account

import android.app.Activity
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import uz.qadam.app.BuildConfig
import uz.qadam.core.account.CloudException
import uz.qadam.core.account.Problem

/** The system's "Sign in with Google" dialog. Offered only when the build has a web client id. */
object GoogleLogin {
    val offered: Boolean get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotEmpty() && BuildConfig.FIREBASE_API_KEY.isNotEmpty()

    /** Returns null when the person closed the dialog. */
    suspend fun ask(activity: Activity): String? {
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build())
            .build()
        try {
            val credential = CredentialManager.create(activity).getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                return GoogleIdTokenCredential.createFrom(credential.data).idToken
            }
            throw CloudException(Problem.SERVER, "unexpected credential ${credential.type}")
        } catch (e: GetCredentialCancellationException) {
            return null
        } catch (e: NoCredentialException) {
            throw CloudException(Problem.NOT_AVAILABLE, "no Google account on this phone")
        } catch (e: GetCredentialException) {
            Log.w("GoogleLogin", e)
            throw CloudException(Problem.SERVER, e.type)
        } catch (e: GoogleIdTokenParsingException) {
            throw CloudException(Problem.SERVER, "unreadable token")
        }
    }
}
