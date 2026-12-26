package rolou

import android.annotation.SuppressLint
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
import java.io.File
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import rolou.audio.Bateria
import rolou.audio.Microfone
import rolou.audio.Saida

private const val CANAL_TRABALHO = "trabalho"
private const val CANAL_AVISOS = "avisos"
private const val ID_TRABALHO = 1
private const val COFRE = "AndroidKeyStore"
private const val CHAVE_MESTRA = "rolou"

/** [icone] é o desenho de uma cor só que o Android põe na barra de cima. */
@SuppressLint("MissingPermission") // O manifesto do módulo android declara a permissão de ver a rede.
class AparelhoAndroid(private val app: Application, internal val icone: Int) : Aparelho {
    internal val trabalhando = MutableStateFlow<Trabalho?>(null)
    /** Chamado quando o Android encerra o tempo de trabalho em segundo plano. */
    var aoEstourar: () -> Unit = {}
    private val avisos = app.getSystemService(NotificationManager::class.java)
    private val energia = app.getSystemService(BatteryManager::class.java)
    private val acordado = app.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rolou:trabalho")

    override val pasta: File = app.filesDir
    override val bateria = Bateria { if (energia.isCharging) null else energia.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 } }
    override val internet = MutableStateFlow(false)

    // shortcut: quatro fios servem à maioria dos celulares, medir com 2 e 6 quando houver um aparelho para testar.
    override val fios = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)

    init {
        atual = this
        avisos.createNotificationChannel(NotificationChannel(CANAL_TRABALHO, "Gravação e transcrição", NotificationManager.IMPORTANCE_LOW))
        avisos.createNotificationChannel(NotificationChannel(CANAL_AVISOS, "Avisos da gravação", NotificationManager.IMPORTANCE_HIGH))
        app.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { internet.value = true }
            override fun onLost(network: Network) { internet.value = false }
        })
    }

    override fun microfone(): Microfone = MicrofoneDoAndroid(app)
    override fun saida(): Saida = SaidaDoAndroid(app)

    @Synchronized
    override fun trabalho(t: Trabalho?) {
        val estava = trabalhando.value
        trabalhando.value = t
        if (t == null) { if (acordado.isHeld) acordado.release(); return }
        if (!acordado.isHeld) acordado.acquire()
        // O Android 12 recusa abrir o serviço com o app fora da tela. O trabalho segue, e se o sistema fechar o app a sessão volta parada.
        if (estava == null) try { app.startForegroundService(Intent(app, Servico::class.java)) } catch (e: IllegalStateException) { }
    }

    override fun alerta(titulo: String, texto: String) = avisos.notify(
        titulo.hashCode(),
        Notification.Builder(app, CANAL_AVISOS).setSmallIcon(icone).setContentTitle(titulo).setContentText(texto)
            .setStyle(Notification.BigTextStyle().bigText(texto)).setContentIntent(abreApp(app)).setAutoCancel(true).build(),
    )

    /** Mora no Android Keystore: o app a usa para cifrar, mas nem ele consegue ler os bytes dela. */
    @Synchronized
    override fun chaveMestra(cria: Boolean): SecretKey {
        val cofre = KeyStore.getInstance(COFRE).apply { load(null) }
        (cofre.getKey(CHAVE_MESTRA, null) as SecretKey?)?.let { return it }
        check(cria) { "Sem chave mestra" }
        val como = KeyGenParameterSpec.Builder(CHAVE_MESTRA, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, COFRE).apply { init(como) }.generateKey()
    }

    internal companion object { var atual: AparelhoAndroid? = null }
}

private fun abreApp(c: Context) =
    PendingIntent.getActivity(c, 0, c.packageManager.getLaunchIntentForPackage(c.packageName), PendingIntent.FLAG_IMMUTABLE)

/** Mantém o app vivo com a tela apagada enquanto grava ou transcreve. */
class Servico : Service() {
    private val escopo = CoroutineScope(Dispatchers.Main)
    private var segue: Job? = null
    /** Parar vale só para este pedido: se a gravação acaba e a transcrição já pediu o serviço de novo, ele continua aberto. */
    private var pedido = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        pedido = startId
        val a = AparelhoAndroid.atual
        val agora = a?.trabalhando?.value
        // O Android exige a notificação em poucos segundos, mesmo que o trabalho já tenha acabado.
        mostra(a, agora ?: Trabalho.Processando("Rolou", 0f))
        if (agora == null) stopSelf(startId)
        else if (segue == null) segue = escopo.launch { a.trabalhando.collect { if (it == null) stopSelf(pedido) else mostra(a, it) } }
        return START_NOT_STICKY
    }

    override fun onDestroy() = escopo.cancel()

    override fun onTimeout(startId: Int, fgsType: Int) {
        AparelhoAndroid.atual?.aoEstourar?.invoke()
        stopSelf()
    }

    private fun mostra(a: AparelhoAndroid?, t: Trabalho) {
        val n = Notification.Builder(this, CANAL_TRABALHO).setSmallIcon(a?.icone ?: android.R.drawable.ic_btn_speak_now)
            .setContentIntent(abreApp(this)).setOngoing(true).setOnlyAlertOnce(true)
        if (Build.VERSION.SDK_INT >= 31) n.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        val tipo = when (t) {
            is Trabalho.Gravando -> {
                if (t.pausado) n.setContentTitle("Gravação pausada").setContentText("Nada está sendo gravado agora.").setShowWhen(false)
                else n.setContentTitle("Gravando a sessão").setContentText("Toque para marcar um momento ou encerrar.")
                    .setUsesChronometer(true).setWhen(System.currentTimeMillis() - (t.segundos * 1000).toLong())
                FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            is Trabalho.Processando -> {
                n.setContentTitle(t.texto).setProgress(100, (t.fracao * 100).toInt(), t.fracao == 0f).setShowWhen(false)
                if (Build.VERSION.SDK_INT >= 35) FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING else FOREGROUND_SERVICE_TYPE_DATA_SYNC
            }
        }
        try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(ID_TRABALHO, n.build(), tipo) else startForeground(ID_TRABALHO, n.build())
        } catch (e: IllegalStateException) {
            // Trocar o tipo do serviço pode ser recusado com o app fora da tela; vale o mesmo que em trabalho().
        }
    }
}
