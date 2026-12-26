package rolou.android

import android.app.Application
import android.content.Context
import android.system.Os
import rolou.AparelhoAndroid
import rolou.Partida
import rolou.Rolou

/** Guarda o app aberto enquanto o processo viver: a gravação continua quando a tela é fechada. */
class RolouApp : Application() {
    /** O ONNX Runtime manda dados de uso e um identificador do aparelho à Microsoft, salvo se esta variável existir quando ele carrega. */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        Os.setenv("ORT_DISABLE_TELEMETRY", "1", true)
    }

    val partida by lazy {
        Partida {
            val aparelho = AparelhoAndroid(this, R.drawable.ic_notificacao)
            Rolou(aparelho).also { r -> aparelho.aoEstourar = { r.paraTudo("O Android parou a transcrição depois de 6 horas em segundo plano. Continue do mesmo ponto.") } }
        }
    }
}
