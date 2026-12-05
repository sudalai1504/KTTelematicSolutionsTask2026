
package com.example.kttask.Activity

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.kttask.MainActivity
import com.example.kttask.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@SuppressLint("CustomSplashScreen")
class Splashscreen : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        setContentView(R.layout.activity_splashscreen)


        ViewCompat.setOnApplyWindowInsetsListener(
            findViewById(R.id.main)
        ) { v, insets ->

            val systemBars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars()
            )

            v.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                systemBars.bottom
            )

            insets
        }


        listOf(
            R.id.ivLogo,
            R.id.tvTitle,
            R.id.tvTagline
        ).forEach { id ->

            findViewById<View>(id).apply {
                alpha = 0f

                animate()
                    .alpha(1f)
                    .setDuration(800)
                    .start()
            }
        }


        lifecycleScope.launch {
            delay(2500)

            val sharedPref = getSharedPreferences("session", MODE_PRIVATE)
            val isLoggedIn = sharedPref.contains("email")

            val targetActivity = if (isLoggedIn) {
                MainActivity::class.java
            } else {
                LoginActivity::class.java
            }

            startActivity(Intent(this@Splashscreen, targetActivity))
            finish()
        }
    }
}
