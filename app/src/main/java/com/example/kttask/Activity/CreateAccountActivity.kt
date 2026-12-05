package com.example.kttask.Activity

import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.kttask.R
import com.example.kttask.Modelclass.AppDatabase
import com.example.kttask.Modelclass.PasswordUtil
import com.example.kttask.Modelclass.User
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch

class CreateAccountActivity : AppCompatActivity() {

    private lateinit var tilName: TextInputLayout
    private lateinit var tilEmail: TextInputLayout
    private lateinit var tilPassword: TextInputLayout
    private lateinit var tilConfirm: TextInputLayout
    private lateinit var etName: TextInputEditText
    private lateinit var etEmail: TextInputEditText
    private lateinit var etPassword: TextInputEditText
    private lateinit var etConfirm: TextInputEditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_create_account)

        tilName = findViewById(R.id.tilName)
        tilEmail = findViewById(R.id.tilEmail)
        tilPassword = findViewById(R.id.tilPassword)
        tilConfirm = findViewById(R.id.tilConfirm)
        etName = findViewById(R.id.etName)
        etEmail = findViewById(R.id.etEmail)
        etPassword = findViewById(R.id.etPassword)
        etConfirm = findViewById(R.id.etConfirm)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.tvLogin).setOnClickListener { finish() }
        findViewById<Button>(R.id.btnSignUp).setOnClickListener { signUp() }
    }

    private fun signUp() {
        val name = etName.text.toString().trim()
        val email = etEmail.text.toString().trim().lowercase()
        val password = etPassword.text.toString()
        val confirm = etConfirm.text.toString()

        tilName.error = null
        tilEmail.error = null
        tilPassword.error = null
        tilConfirm.error = null

        when {
            name.isEmpty() -> {
                tilName.error = "Name enter pannunga"
                return
            }
            !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> {
                tilEmail.error = "Valid email enter pannunga"
                return
            }
            password.length < 6 -> {
                tilPassword.error = "Password minimum 6 characters irukanum"
                return
            }
            !PasswordUtil.isValid(password) -> {
                tilPassword.error = "Oru special character (@, #, $, ! ...) irukanum"
                return
            }
            password != confirm -> {
                tilConfirm.error = "Password match aagala"
                return
            }
        }

        val dao = AppDatabase.get(this).userDao()

        lifecycleScope.launch {
            if (dao.findByEmail(email) != null) {
                tilEmail.error = "Indha email already register aayiduchu"
                return@launch
            }

            val salt = PasswordUtil.generateSalt()
            val hash = PasswordUtil.hash(password, salt)
            dao.insert(User(email = email, name = name, passwordHash = hash, salt = salt))

            Toast.makeText(
                this@CreateAccountActivity,
                "Account created successfully!",
                Toast.LENGTH_SHORT
            ).show()
            finish()
        }
    }
}