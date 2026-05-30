package com.coco.digitalclasstreasurer

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.coco.digitalclasstreasurer.databinding.ActivityLoginBinding

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var db: AppDatabase

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        db = AppDatabase.getDatabase(this)
        ensureDefaultUser()
        setupAction()
    }

    private fun ensureDefaultUser() {
        lifecycleScope.launch {
            val existingUser = db.userDao().getUserSync()
            if (existingUser == null) {
                // Create a default treasurer account
                val defaultUser = User(
                    name = "Aditya Pratama",
                    role = "Bendahara Utama",
                    className = "XI MIPA 2",
                    email = "admin@school.com",
                    nisn = "12345678",
                    password = "admin"
                )
                db.userDao().insertOrUpdateUser(defaultUser)
            }
        }
    }

    private fun setupAction() {
        binding.btnLogin.setOnClickListener {
            val input = binding.etEmail.text.toString()
            val password = binding.etPassword.text.toString()

            if (input.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Harap isi email/NISN dan password", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            lifecycleScope.launch {
                val user = db.userDao().getUserSync()
                if (user != null && (input == user.email || input == user.nisn) && password == user.password) {
                    startActivity(Intent(this@LoginActivity, MainActivity::class.java))
                    finish()
                } else {
                    Toast.makeText(this@LoginActivity, "Email/NISN atau Password salah", Toast.LENGTH_SHORT).show()
                }
            }
        }

        binding.tvForgotPassword.setOnClickListener {
            Toast.makeText(this, "Fitur Lupa Password diklik", Toast.LENGTH_SHORT).show()
        }

        binding.btnGoogle.setOnClickListener {
            Toast.makeText(this, "Masuk dengan Google", Toast.LENGTH_SHORT).show()
        }

        binding.tvRegister.setOnClickListener {
            Toast.makeText(this, "Daftar sebagai anggota baru", Toast.LENGTH_SHORT).show()
        }
    }
}