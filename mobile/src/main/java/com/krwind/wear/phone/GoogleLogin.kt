package com.krwind.wear.phone

import android.app.Activity
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.krwind.wear.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * 구글 계정 고르기 창. 구글 비밀번호는 이 앱을 거치지 않는다.
 * 구글에는 nonce 의 해시를, 서버에는 원본을 보내서 남이 가로챈 토큰을 다시 쓰지 못하게 한다.
 */
object GoogleLogin {
    class Token(val idToken: String, val nonce: String, val email: String)

    /** 화면에 보여 줄 말. 비어 있으면 그냥 닫은 것 */
    class Stop(message: String) : Exception(message)

    val ready: Boolean get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    suspend fun ask(activity: Activity): Token {
        if (!ready) throw Stop("구글 로그인은 아직 준비 중이에요")
        val nonce = hex(ByteArray(32).also { SecureRandom().nextBytes(it) })
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).setNonce(hash(nonce)).build()
        val c = try {
            withContext(Dispatchers.Main) {
                CredentialManager.create(activity).getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build()).credential
            }
        } catch (e: GetCredentialCancellationException) {
            // 앱 서명이 구글에 등록되지 않았을 때도 '취소'로 온다
            throw Stop(if ("[16]" in e.message.orEmpty()) "구글 로그인을 열지 못했어요. 앱을 업데이트한 뒤 다시 해 주세요" else "")
        } catch (e: NoCredentialException) {
            throw Stop("폰에 구글 계정을 먼저 추가해 주세요")
        } catch (e: Exception) {
            Log.w("WindLog", "google: " + e.javaClass.simpleName)
            throw Stop("구글 로그인을 열지 못했어요. 잠시 뒤 다시 해 주세요")
        }
        if (c !is CustomCredential || c.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) throw Stop("구글 계정을 골라 주세요")
        val g = GoogleIdTokenCredential.createFrom(c.data)
        return Token(g.idToken, nonce, g.id)
    }

    private fun hash(s: String) = hex(MessageDigest.getInstance("SHA-256").digest(s.toByteArray()))
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
}
