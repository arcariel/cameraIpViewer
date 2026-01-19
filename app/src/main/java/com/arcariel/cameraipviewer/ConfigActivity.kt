package com.arcariel.cameraipviewer

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.regex.Pattern

class ConfigActivity : AppCompatActivity() {

    private lateinit var etIpAddress: EditText
    private lateinit var etPort: EditText
    private lateinit var etUsername: EditText
    private lateinit var etPassword: EditText
    private lateinit var etRtspUrl: EditText
    private lateinit var btnSave: Button
    private lateinit var btnTest: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_config)

        etIpAddress = findViewById(R.id.etIpAddress)
        etPort = findViewById(R.id.etPort)
        etUsername = findViewById(R.id.etUsername)
        etPassword = findViewById(R.id.etPassword)
        etRtspUrl = findViewById(R.id.etRtspUrl)
        btnSave = findViewById(R.id.btnSave)
        btnTest = findViewById(R.id.btnTest)

        loadSavedConfig()

        btnSave.setOnClickListener { saveConfig() }
        btnTest.setOnClickListener { testRTSPConnection() }
        
        // El botón de descubrir cámaras se puede dejar o quitar según prefieras. 
        // Por ahora lo simplificamos no añadiendo lógica extra compleja.
        findViewById<Button>(R.id.btnDiscover)?.setOnClickListener {
            Toast.makeText(this, "Funcionalidad simplificada. Ingrese los datos manualmente.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadSavedConfig() {
        val prefs = getSharedPreferences("CamaraConfig", MODE_PRIVATE)
        etIpAddress.setText(prefs.getString("ip_address", ""))
        etPort.setText(prefs.getString("port", "554"))
        etUsername.setText(prefs.getString("username", "admin"))
        etPassword.setText(prefs.getString("password", ""))
        etRtspUrl.setText(prefs.getString("rtsp_url", ""))
    }

    private fun saveConfig() {
        val ip = etIpAddress.text.toString().trim()
        val port = etPort.text.toString().trim()
        val username = etUsername.text.toString().trim()
        val password = etPassword.text.toString().trim()
        var rtspUrl = etRtspUrl.text.toString().trim()

        if (rtspUrl.isEmpty() && ip.isNotEmpty()) {
            rtspUrl = if (username.isNotEmpty() && password.isNotEmpty()) {
                "rtsp://$username:$password@$ip:$port/stream1"
            } else {
                "rtsp://$ip:$port/stream1"
            }
            etRtspUrl.setText(rtspUrl)
        }

        getSharedPreferences("CamaraConfig", MODE_PRIVATE).edit {
            putString("ip_address", ip)
            putString("port", port)
            putString("username", username)
            putString("password", password)
            putString("rtsp_url", rtspUrl)
        }

        Toast.makeText(this, "Configuración guardada", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun testRTSPConnection() {
        val rtspUrl = etRtspUrl.text.toString().trim()
        if (rtspUrl.isEmpty()) {
            Toast.makeText(this, "Ingresa una URL RTSP", Toast.LENGTH_SHORT).show()
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            val (host, port) = extractHostPort(rtspUrl)
            val result = try {
                Socket().use { it.connect(InetSocketAddress(host, port), 3000) }
                true
            } catch (e: Exception) {
                false
            }

            withContext(Dispatchers.Main) {
                if (result) {
                    Toast.makeText(this@ConfigActivity, "✅ Puerto $port abierto en $host", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@ConfigActivity, "❌ No se pudo conectar a $host:$port", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun extractHostPort(url: String): Pair<String, Int> {
        val pattern = Pattern.compile("rtsp://(?:[^:@/]+:[^:@/]+@)?([^:/]+)(?::(\\d+))?")
        val matcher = pattern.matcher(url)
        return if (matcher.find()) {
            val host = matcher.group(1) ?: ""
            val port = matcher.group(2)?.toIntOrNull() ?: 554
            Pair(host, port)
        } else Pair("", 554)
    }
}
