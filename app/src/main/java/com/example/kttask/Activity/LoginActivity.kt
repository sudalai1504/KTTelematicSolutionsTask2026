package com.example.kttask.Activity

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.util.Patterns
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.lifecycleScope
import com.example.kttask.MainActivity
import com.example.kttask.Modelclass.AppDatabase
import com.example.kttask.Modelclass.PasswordUtil
import com.example.kttask.Modelclass.User
import com.example.kttask.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var tilEmail: TextInputLayout
    private lateinit var tilPassword: TextInputLayout

    private lateinit var etEmail: TextInputEditText
    private lateinit var etPassword: TextInputEditText
    private lateinit var btnLogin: Button
    private lateinit var btnGoogle: Button

    @SuppressLint("MissingInflatedId")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)


        enableEdgeToEdge()
        setContentView(R.layout.activity_login)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        tilEmail = findViewById(R.id.tilEmail)
        tilPassword = findViewById(R.id.tilPassword)
        etEmail = findViewById(R.id.etEmail)
        etPassword = findViewById(R.id.etPassword)
        btnLogin = findViewById(R.id.btnLogin)
        btnGoogle = findViewById(R.id.btnGoogle)

        btnLogin.setOnClickListener { attemptLogin() }

        etPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptLogin()
                true
            } else {
                false
            }
        }

        btnGoogle.setOnClickListener { performGoogleSignIn() }

        findViewById<TextView>(R.id.tvSignUp).setOnClickListener {
            startActivity(Intent(this, CreateAccountActivity::class.java))
        }

        etEmail.doOnTextChanged { tilEmail.error = null }
        etPassword.doOnTextChanged { tilPassword.error = null }
    }


    private fun performGoogleSignIn() {
        btnGoogle.isEnabled = false

        val credentialManager = CredentialManager.create(this)


        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(getString(R.string.default_web_client_id))
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        lifecycleScope.launch {
            try {
                val result = credentialManager.getCredential(this@LoginActivity, request)
                val credential = result.credential

                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val google = GoogleIdTokenCredential.createFrom(credential.data)
                    val email = google.id.trim().lowercase()
                    val name = google.displayName ?: email.substringBefore("@")
                    handleGoogleSignInSuccess(email, name)
                } else {
                    Log.e("LoginActivity", "Unexpected credential type: ${credential.type}")
                    toast("Unexpected credential type")
                    btnGoogle.isEnabled = true
                }
            } catch (e: GetCredentialCancellationException) {

                btnGoogle.isEnabled = true
            } catch (e: NoCredentialException) {
                Log.e("LoginActivity", "No credential: ${e.message}", e)
                toast("No Google account found. Add one in device settings.")
                btnGoogle.isEnabled = true
            } catch (e: GetCredentialException) {
                Log.e("LoginActivity", "Sign-in failed: ${e.type} - ${e.message}", e)
                toast("Google Sign-In failed: ${e.message}")
                btnGoogle.isEnabled = true
            } catch (e: GoogleIdTokenParsingException) {
                Log.e("LoginActivity", "Invalid Google token", e)
                toast("Invalid Google token")
                btnGoogle.isEnabled = true
            } catch (e: Exception) {
                Log.e("LoginActivity", "Unexpected error: ${e.message}", e)
                toast("Something went wrong. Please try again.")
                btnGoogle.isEnabled = true
            }
        }
    }

    private suspend fun handleGoogleSignInSuccess(email: String, name: String) {
        val userDao = AppDatabase.get(this@LoginActivity).userDao()
        val existingUser = userDao.findByEmail(email)

        if (existingUser == null) {
            userDao.insert(
                User(
                    email = email,
                    name = name,
                    passwordHash = "",
                    salt = ""
                )
            )
        }

        val finalName = existingUser?.name ?: name

        getSharedPreferences("session", Context.MODE_PRIVATE)
            .edit()
            .putString("email", email)
            .putString("name", finalName)
            .apply()

        toast("Welcome, $finalName!")

        val intent = Intent(this@LoginActivity, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    private fun attemptLogin() {
        val email = etEmail.text.toString().trim().lowercase()
        val password = etPassword.text.toString()

        var valid = true


        if (email.isEmpty()) {
            tilEmail.error = "Email is required"
            valid = false
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            tilEmail.error = "Enter a valid email"
            valid = false
        }


        if (password.isEmpty()) {
            tilPassword.error = "Password is required"
            valid = false
        } else if (password.length < 6) {
            tilPassword.error = "Minimum 6 characters"
            valid = false
        }

        if (!valid) return

        btnLogin.isEnabled = false

        lifecycleScope.launch {
            val user = AppDatabase.get(this@LoginActivity)
                .userDao()
                .findByEmail(email)

            if (user == null) {
                tilEmail.error = "Account not found. Please sign up"
                btnLogin.isEnabled = true
                return@launch
            }


            if (user.passwordHash.isEmpty()) {
                tilEmail.error = "This account uses Google Sign-In"
                btnLogin.isEnabled = true
                return@launch
            }

            val hash = PasswordUtil.hash(password, user.salt)

            if (hash != user.passwordHash) {
                tilPassword.error = "Incorrect password"
                btnLogin.isEnabled = true
                return@launch
            }


            getSharedPreferences("session", Context.MODE_PRIVATE)
                .edit()
                .putString("email", user.email)
                .putString("name", user.name)
                .apply()

            toast("Welcome, ${user.name}!")

            val intent = Intent(this@LoginActivity, MainActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun TextInputEditText.doOnTextChanged(action: () -> Unit) {
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                action()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }
}