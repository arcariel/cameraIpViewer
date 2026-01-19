package com.arcariel.cameraipviewer

import android.content.Intent
import android.media.MediaScannerConnection
import android.os.Bundle
import android.os.Environment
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
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.transformer.Transformer
import androidx.media3.ui.PlayerView
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity(), Player.Listener {

    private lateinit var playerView: PlayerView
    private lateinit var tvStatus: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var btnRecord: Button
    
    private var player: ExoPlayer? = null
    private var rtspUrl: String = ""
    private var isConnecting = false
    
    // Reintentos y Control de Latencia
    private val retryHandler = Handler(Looper.getMainLooper())
    private val retryRunnable = Runnable { connect() }
    private val latencyCheckHandler = Handler(Looper.getMainLooper())
    private var lastPositionUpdate: Long = 0
    private var lastSystemTime: Long = 0

    // Grabación: 24 archivos de 1 hora cada uno
    private var transformer: Transformer? = null
    private var isRecording = false
    private val recordingHandler = Handler(Looper.getMainLooper())
    private var currentOutputFile: File? = null
    private val MAX_RECORDING_TIME_MS = 3600000L // 1 hora
    private val MAX_FILES = 24 // Mantiene las últimas 24 horas

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        playerView = findViewById(R.id.playerView)
        tvStatus = findViewById(R.id.tvStatus)
        progressBar = findViewById(R.id.progressBar)
        btnRecord = findViewById(R.id.btnRecord)

        findViewById<Button>(R.id.btnConnect).setOnClickListener { 
            isConnecting = true
            connect() 
        }
        findViewById<Button>(R.id.btnDisconnect).setOnClickListener { 
            isConnecting = false
            stopRecording()
            disconnect() 
        }
        findViewById<Button>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, ConfigActivity::class.java))
        }

        btnRecord.setOnClickListener {
            if (isRecording) stopRecording() else startRecording()
        }

        initializePlayer()
        setupTransformer()
        startLatencyMonitor()
    }

    private fun initializePlayer() {
        // Configuración para latencia mínima
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(1000, 2500, 500, 1000)
            .build()

        player = ExoPlayer.Builder(this)
            .setLoadControl(loadControl)
            .build().also {
                playerView.player = it
                it.addListener(this)
            }
    }

    private fun startLatencyMonitor() {
        latencyCheckHandler.postDelayed(object : Runnable {
            override fun run() {
                player?.let { p ->
                    if (p.isPlaying) {
                        val currentPos = p.currentPosition
                        val currentTime = System.currentTimeMillis()
                        if (lastPositionUpdate > 0) {
                            val posDiff = currentPos - lastPositionUpdate
                            val timeDiff = currentTime - lastSystemTime
                            // Si el video se retrasa más de 5 segundos respecto al tiempo real, refrescar
                            if (timeDiff - posDiff > 5000) { 
                                tvStatus.text = "Sincronizando flujo..."
                                refreshStream()
                            }
                        }
                        lastPositionUpdate = currentPos
                        lastSystemTime = currentTime
                    }
                }
                latencyCheckHandler.postDelayed(this, 10000)
            }
        }, 10000)
    }

    private fun refreshStream() {
        val wasRecording = isRecording
        if (wasRecording) stopRecording()
        player?.stop()
        connect()
        if (wasRecording) {
            // Reiniciar grabación tras refrescar el stream
            Handler(Looper.getMainLooper()).postDelayed({ startRecording() }, 3000)
        }
    }

    private fun setupTransformer() {
        transformer = Transformer.Builder(this).build()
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
        if (rtspUrl.isEmpty()) return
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
        lastPositionUpdate = 0
    }

    private fun startRecording() {
        if (rtspUrl.isEmpty()) return
        cleanupOldFiles() // Borra el archivo más antiguo si ya hay 24
        
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val fileName = "IPCAM_$timeStamp.mp4"
        val storageDir = getExternalFilesDir(Environment.DIRECTORY_MOVIES)
        currentOutputFile = File(storageDir, fileName)

        try {
            transformer?.start(MediaItem.fromUri(rtspUrl), currentOutputFile!!.absolutePath)
            isRecording = true
            btnRecord.text = "Detener Rec"
            btnRecord.backgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.GRAY)
            
            Toast.makeText(this, "Grabando en: ${storageDir?.name}", Toast.LENGTH_SHORT).show()
            
            // Programar cierre de archivo y apertura de uno nuevo cada hora
            recordingHandler.postDelayed({ 
                if (isRecording) { 
                    stopRecording()
                    startRecording() 
                } 
            }, MAX_RECORDING_TIME_MS)
        } catch (e: Exception) {
            Toast.makeText(this, "Error al grabar: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopRecording() {
        if (!isRecording) return
        transformer?.cancel()
        recordingHandler.removeCallbacksAndMessages(null)
        isRecording = false
        btnRecord.text = "Grabar"
        btnRecord.backgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.RED)
        
        // Notificar a la Galería para que el video sea visible
        currentOutputFile?.let { file ->
            MediaScannerConnection.scanFile(this, arrayOf(file.absolutePath), arrayOf("video/mp4"), null)
        }
    }

    private fun cleanupOldFiles() {
        val storageDir = getExternalFilesDir(Environment.DIRECTORY_MOVIES)
        val files = storageDir?.listFiles { f -> f.name.startsWith("IPCAM_") && f.name.endsWith(".mp4") }
        // Si hay 24 o más, borramos los más antiguos para dejar espacio al nuevo
        if (files != null && files.size >= MAX_FILES) {
            files.sortBy { it.lastModified() }
            val filesToDelete = files.size - MAX_FILES + 1
            for (i in 0 until filesToDelete) {
                files[i].delete()
            }
        }
    }

    override fun onPlaybackStateChanged(state: Int) {
        if (state == Player.STATE_READY) {
            progressBar.visibility = View.GONE
            tvStatus.text = "Transmitiendo..."
            isConnecting = true
            lastPositionUpdate = 0
        } else if (state == Player.STATE_ENDED && isConnecting) {
            scheduleRetry()
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        progressBar.visibility = View.GONE
        tvStatus.text = "Error de red. Reintentando..."
        if (isConnecting) scheduleRetry()
    }

    private fun scheduleRetry() {
        retryHandler.removeCallbacks(retryRunnable)
        retryHandler.postDelayed(retryRunnable, 5000)
    }

    override fun onDestroy() {
        super.onDestroy()
        latencyCheckHandler.removeCallbacksAndMessages(null)
        stopRecording()
        retryHandler.removeCallbacks(retryRunnable)
        player?.release()
        player = null
    }
}
