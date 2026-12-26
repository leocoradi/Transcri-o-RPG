package rolou

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import java.io.IOException
import rolou.audio.FILA
import rolou.audio.Microfone
import rolou.audio.Saida
import rolou.audio.SemMicrofone
import rolou.audio.TAXA

@SuppressLint("MissingPermission") // A tela pede a permissão; se ela for tirada no meio, abrir falha como microfone ocupado.
internal class MicrofoneDoAndroid(contexto: Context) : Microfone {
    private val sistema = contexto.getSystemService(AudioManager::class.java)
    private val gravador = try {
        // Dois segundos de folga: se o sistema engasgar, o som espera na fila.
        AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, TAXA, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, TAXA * 4)
    } catch (e: IllegalArgumentException) {
        throw SemMicrofone("sem permissão")
    }

    init {
        if (gravador.state == AudioRecord.STATE_INITIALIZED) gravador.startRecording()
        if (gravador.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            gravador.release()
            throw SemMicrofone("ocupado")
        }
    }

    override fun le(destino: ShortArray): Int {
        val n = gravador.read(destino, 0, destino.size)
        if (n <= 0) throw SemMicrofone("leitura $n")
        return n
    }

    override val tomado: Boolean
        get() = if (Build.VERSION.SDK_INT >= 29) gravador.activeRecordingConfiguration?.isClientSilenced == true
        else sistema.mode == AudioManager.MODE_IN_CALL || sistema.mode == AudioManager.MODE_IN_COMMUNICATION

    override fun close() = gravador.release()
}

/** Para de tocar quando chega uma ligação ou quando o fone é desconectado: a sessão não pode sair no alto-falante sem querer. */
internal class SaidaDoAndroid(private val contexto: Context) : Saida {
    @Volatile private var calada = false
    private val sistema = contexto.getSystemService(AudioManager::class.java)
    private val tipo = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val pedido = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(tipo).setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener { if (it < 0) calada = true }.build()
    private val fone = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { calada = true }
    }
    private val faixa: AudioTrack

    init {
        if (sistema.requestAudioFocus(pedido) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) throw IOException("outro app está tocando")
        contexto.registerReceiver(fone, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        val formato = AudioFormat.Builder().setSampleRate(TAXA).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        val minimo = AudioTrack.getMinBufferSize(TAXA, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        faixa = AudioTrack.Builder().setAudioAttributes(tipo).setAudioFormat(formato).setBufferSizeInBytes(maxOf(minimo, FILA * 2)).build()
        faixa.play()
    }

    override fun escreve(som: ShortArray) {
        if (calada || faixa.write(som, 0, som.size) < 0) throw IOException("a saída de som mudou")
    }

    override fun close() {
        faixa.release()
        contexto.unregisterReceiver(fone)
        sistema.abandonAudioFocusRequest(pedido)
    }
}
