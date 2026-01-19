package com.arcariel.cameraipviewer

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.PlayerView

class MainActivity : AppCompatActivity(), Player.Listener {

    private lateinit var playerView: PlayerView
    private lateinit var tvStatus: TextView
    private lateinit var progressBar: ProgressBar
    private var player: ExoPlayer? = null
    private var rtspUrl: String = ""
    private var isConnecting = false
    private val retryHandler = Handler(Looper.getMainLooper())
    private val retryRunnable = Runnable { connect() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        playerView = findViewById(R.id.playerView)
        tvStatus = findViewById(R.id.tvStatus)
        progressBar = findViewById(R.id.progressBar)

        findViewById<Button>(R.id.btnConnect).setOnClickListener { 
            isConnecting = true
            connect() 
        }
        findViewById<Button>(R.id.btnDisconnect).setOnClickListener { 
            isConnecting = false
            disconnect() 
        }
        findViewById<Button>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, ConfigActivity::class.java))
        }

        initializePlayer()
    }

    private fun initializePlayer() {
        player = ExoPlayer.Builder(this).build().also {
            playerView.player = it
            it.addListener(this)
        }
    }

    override fun onResume() {
        super.onResume()
        val prefs = getSharedPreferences("CamaraConfig", MODE_PRIVATE)
        rtspUrl = prefs.getString("rtsp_url", "") ?: ""
        if (rtspUrl.isEmpty()) {
            tvStatus.text = "Configure la cámara en ajustes"
        } else if (!isConnecting) {
            tvStatus.text = "Listo para conectar"
        }
    }

    private fun connect() {
        if (rtspUrl.isEmpty()) {
            Toast.makeText(this, "Configure la URL primero", Toast.LENGTH_SHORT).show()
            isConnecting = false
            return
        }

        retryHandler.removeCallbacks(retryRunnable)
        
        val mediaSource = RtspMediaSource.Factory()
            .setForceUseRtpTcp(true)
            .createMediaSource(MediaItem.fromUri(rtspUrl))

        player?.setMediaSource(mediaSource)
        player?.prepare()
        player?.play()
        
        tvStatus.text = "Conectando..."
        progressBar.visibility = View.VISIBLE
    }

    private fun disconnect() {
        retryHandler.removeCallbacks(retryRunnable)
        player?.stop()
        player?.clearMediaItems()
        tvStatus.text = "Desconectado"
        progressBar.visibility = View.GONE
        isConnecting = false
    }

    override fun onPlaybackStateChanged(state: Int) {
        when (state) {
            Player.STATE_BUFFERING -> {
                progressBar.visibility = View.VISIBLE
                if (isConnecting) tvStatus.text = "Cargando stream..."
            }
            Player.STATE_READY -> {
                progressBar.visibility = View.GONE
                tvStatus.text = "Transmitiendo..."
                isConnecting = true
            }
            Player.STATE_IDLE -> {
                progressBar.visibility = View.GONE
            }
            Player.STATE_ENDED -> {
                tvStatus.text = "Transmisión finalizada. Reintentando..."
                if (isConnecting) scheduleRetry()
            }
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        progressBar.visibility = View.GONE
        tvStatus.text = "Error de conexión. Reintentando en 5s..."
        if (isConnecting) {
            scheduleRetry()
        }
    }

    private fun scheduleRetry() {
        retryHandler.removeCallbacks(retryRunnable)
        retryHandler.postDelayed(retryRunnable, 5000)
    }

    override fun onDestroy() {
        super.onDestroy()
        retryHandler.removeCallbacks(retryRunnable)
        player?.release()
        player = null
    }
}
