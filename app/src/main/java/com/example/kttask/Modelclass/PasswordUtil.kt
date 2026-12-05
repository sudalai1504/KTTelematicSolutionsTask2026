package com.example.kttask.Modelclass


import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

object PasswordUtil {

    private val PASSWORD_REGEX = Regex("^(?=.*[^A-Za-z0-9]).{6,}$")

    fun isValid(password: String): Boolean = PASSWORD_REGEX.matches(password)

    fun generateSalt(): String {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        return Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    fun hash(password: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(Base64.decode(salt, Base64.NO_WRAP))
        val bytes = md.digest(password.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}