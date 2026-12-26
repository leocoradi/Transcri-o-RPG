package rolou.android

import android.app.Application
import rolou.AparelhoAndroid
import rolou.Partida
import rolou.Rolou

/** Guarda o app aberto enquanto o processo viver: a gravação continua quando a tela é fechada. */
class RolouApp : Application() {
    val partida by lazy {
        Partida {
            val aparelho = AparelhoAndroid(this, R.drawable.ic_notificacao)
            Rolou(aparelho).also { r -> aparelho.aoEstourar = { r.paraTudo("O Android parou a transcrição depois de 6 horas em segundo plano. Continue do mesmo ponto.") } }
        }
    }
}
