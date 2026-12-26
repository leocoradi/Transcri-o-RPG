package rolou.ui

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.CountDownLatch
import kotlin.io.path.createTempDirectory
import kotlin.math.pow
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import rolou.Andamento
import rolou.Aparelho
import rolou.Rolou
import rolou.audio.BYTES_POR_SEGUNDO
import rolou.audio.Microfone
import rolou.audio.TAXA
import rolou.dados.Campanha
import rolou.dados.Etapa
import rolou.dados.Fala
import rolou.dados.Pessoa
import rolou.dados.Sessao
import rolou.dados.Transcricao
import rolou.dados.json
import rolou.llm.Feita
import rolou.llm.Funcao
import rolou.llm.LOCAL
import rolou.llm.Provedor
import rolou.llm.Uso
import rolou.llm.objetoDe

/**
 * As telas do README e dos guias, com uma sessão de exemplo de 3 h 42 min. Quando uma tela mudar, rode este teste e copie
 * compartilhado/build/telas/doc para docs/imagens.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class DocumentacaoTest {
    private val pasta = createTempDirectory("rolou").toFile()
    @AfterTest fun limpa() { pasta.deleteRecursively() }

    private val s1 = listOf(Tela.Sessoes, Tela.Sessao("s1"))

    /** A mesma tela clara e escura, na moldura de um celular ou de uma janela. */
    private fun tira(nome: String, r: Rolou, pilha: List<Tela>, computador: Boolean = false, temas: List<Boolean> = listOf(false, true), faz: suspend SkikoComposeUiTest.() -> Unit) = temas.map { escuro ->
        lateinit var pronta: Image
        cena(r, pilha, if (computador) 1200 else 412, if (computador) 760 else 860, escuro) {
            faz()
            foto("doc-${como(nome, escuro)}")
            pronta = emoldura(captureToImage(), escuro, computador)
        }
        pronta.also { guarda(como(nome, escuro), it) }
    }

    private fun SkikoComposeUiTest.espera(texto: String) = waitUntil(timeoutMillis = 20_000) { onAllNodesWithText(texto, substring = true).fetchSemanticsNodes().isNotEmpty() }
    /** Toca sem deixar o realce de foco, que só aparece para quem usa teclado. */
    private fun SemanticsNodeInteraction.aciona() { performSemanticsAction(SemanticsActions.OnClick) }
    private fun SkikoComposeUiTest.aba(nome: String) = onNodeWithText(nome).aciona()
    /** Rola até [texto] ficar a [folga] pixels do alto da lista. */
    private fun SkikoComposeUiTest.sobe(texto: String, folga: Int) {
        val lista = onAllNodes(hasScrollToNodeAction()).onLast()
        lista.performScrollToNode(hasText(texto, substring = true))
        val falta = onAllNodesWithText(texto, substring = true).onFirst().fetchSemanticsNode().positionInRoot.y - lista.fetchSemanticsNode().positionInRoot.y - folga
        lista.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, falta) }
        waitForIdle()
    }
    /** A cena da ponte. Vai direto pelo número: procurar o texto passaria por mil falas, tela por tela. */
    private fun SkikoComposeUiTest.naPonte(r: Rolou) {
        espera("Da última vez")
        onAllNodes(hasScrollToNodeAction()).onLast().performScrollToIndex(1 + r.acervo.transcricao("s1")!!.falaEm(4331.0))
        espera("A ponte cede")
    }

    @Test fun `da lista ao resumo basico`() {
        val r = mesa()
        tira("sessoes", r, listOf(Tela.Sessoes)) { espera("A travessia do poço") }
        tira("nova", r, listOf(Tela.Sessoes, Tela.Nova)) { espera("Cabem cerca de"); onNodeWithText("Todo mundo concordou").aciona() }
        tira("campanha", r, listOf(Tela.Campanhas, Tela.Campanha("c1"))) { espera("Farol de Sarn") }
        tira("ajustes", r, listOf(Tela.Ajustes)) { espera("No aparelho, preciso") }
        tira("transcrevendo", r, listOf(Tela.Sessoes, Tela.Sessao("s2"))) { espera("Faltam cerca de") }
        tira("transcricao", r, s1) { naPonte(r); r.ouve(4340.5) }
        r.tocador.pausa()
        tira("busca", r, s1) { espera("Da última vez"); onNodeWithContentDescription("Buscar na transcrição").aciona(); onNodeWithText("Buscar na transcrição").performTextInput("corda"); espera("4 trechos") }
        tira("quem-falou", r, s1) { naPonte(r); onAllNodesWithText("Duda").onFirst().aciona(); espera("Quem falou?") }
        tira("pessoas", r, s1) { espera("Da última vez"); aba("Pessoas"); espera("Ouça a amostra") }
        tira("resumo-basico", r, s1) { espera("Da última vez"); aba("Resumo"); espera("Feito no aparelho"); sobe("Nomes do glossário", 40) }
        tira("exportar", r, s1) { espera("Da última vez"); onNodeWithContentDescription("Copiar ou exportar").aciona(); espera("Formato do arquivo") }
    }

    @Test fun `com LLM`() {
        val r = mesa()
        val c = r.chaves.cadastra(Provedor.OpenAI, "Pessoal", "sk-teste-0123456789abcdef4f2a")
        r.ajusta { it.copy(ligadas = setOf(Funcao.Resumo, Funcao.Revisao), usos = Funcao.entries.associateWith { f -> Provedor.OpenAI.sugere(f)!!.let { s -> Uso(c.id, s.modelo, s.entrada, s.saida) } }) }
        tira("custo", r, s1) { espera("Da última vez"); aba("Resumo"); espera("Custo estimado") }
        r.devolve(Funcao.Resumo, resumoNarrativo(r))
        tira("resumo-narrativo", r, s1) { espera("Da última vez"); aba("Resumo"); espera("Feito com LLM") }

        val certa = r.acervo.transcricao("s1")!!
        val erros = listOf("poço de Ormuã" to "poço de hormoan", "o Tadeu deu para a Ilka no farol" to "o tadeo deu para a Elka no farol", "metros, já meio puída. Quem" to "metros já meio puída quem")
        val ouvida = certa.falas.map { f -> if (f.ini in 4330.0..4370.0) f.copy(texto = erros.fold(f.texto!!) { t, (bom, ruim) -> t.replace(bom, ruim) }) else f }
        r.acervo.salva("s1", certa.copy(falas = ouvida))
        val mudam = ouvida.indices.filter { ouvida[it] != certa.falas[it] }
        r.devolve(Funcao.Revisao, """{"mudancas":[${mudam.joinToString { """{"fala":$it,"texto":"${certa.falas[it].texto}"}""" }}]}""")
        tira("revisao", r, s1 + Tela.Revisao("s1")) { espera("3 mudanças em nomes") }
    }

    @Test fun `modelo no computador`() {
        val r = mesa(AparelhoFalso(pasta, temOllama = true))
        r.ajusta { it.copy(ligadas = setOf(Funcao.Resumo), usos = mapOf(Funcao.Resumo to Uso(LOCAL.id, "qwen4", 0.0))) }
        tira("modelo-local", r, s1, computador = true) { espera("Da última vez"); aba("Resumo"); espera("faz tudo neste computador"); aba("Trocar provedor"); espera("Pelo Ollama") }
    }

    @Test fun `gravando, e a imagem de abertura`() {
        val celulares = listOf(false, true).flatMap { escuro ->
            val aberta = CountDownLatch(1)
            val r = mesa(MicrofoneAdiantado(AparelhoFalso(File(pasta, "gravando-$escuro")), aberta))
            r.grava("c1", "O sino de Sarn")
            val g = r.gravacao.value!!
            r.marca(g.sessao, 612.0)
            r.marca(g.sessao, 1980.0)
            tira("gravando", r, listOf(Tela.Sessoes, Tela.Gravando), temas = listOf(escuro)) {
                espera("Marcar momento (2)")
                aberta.countDown()
                espera("0:42:18")
            }.also { g.gravador.encerra() }
        }
        val r = mesa()
        val janelas = tira("computador", r, s1, computador = true) { naPonte(r); r.ouve(4340.5) }
        r.tocador.pausa()
        for (escuro in listOf(false, true)) guarda(como("capa", escuro), (if (escuro) 1 else 0).let { celularNaFrente(janelas[it], celulares[it]) })
    }

    /** Três sessões do tamanho de uma noite de jogo. O arquivo de som é quase todo vazio: só os pontos que a tela desenha têm volume. */
    private fun mesa(aparelho: Aparelho = AparelhoFalso(File(pasta, "mesa"))): Rolou {
        val r = Rolou(aparelho)
        r.acervo.salva(Campanha("c1", "Costa de Ormuã", listOf("Ordem do Sal", "Farol de Sarn", "Tadeu", "Ilka", "Ormuã")))
        val t = noite()
        val hoje = System.currentTimeMillis()
        fun sessao(id: String, campanha: String, nome: String, dias: Int, segundos: Double, amostras: List<ClosedFloatingPointRange<Double>> = emptyList()) {
            val som = File(r.acervo.pastaSom(id), "00001.wav").also { it.parentFile.mkdirs() }
            RandomAccessFile(som, "rw").use { f ->
                f.setLength(44 + (segundos * BYTES_POR_SEGUNDO).toLong())
                val pontos = List(48) { segundos * (it + 0.5) / 48 } + amostras.flatMap { o -> List(28) { o.start + (o.endInclusive - o.start) * (it + 0.5) / 28 } }
                pontos.forEachIndexed { i, p ->
                    val v = volume(i * 7).toInt()
                    f.seek(44 + (p * TAXA).toLong() * 2)
                    f.write(ByteArray(TAXA / 5) { b -> (if (b % 2 == 0) v else v shr 8).toByte() })
                }
            }
            r.acervo.salva(Sessao(id, campanha, nome, hoje - dias * 86_400_000L, segundos, Etapa.Parada))
        }
        sessao("s1", "c1", "A travessia do poço", 14, DURACAO, t.pessoas.mapNotNull { t.amostra(it.id) })
        sessao("s2", "c1", "O farol apagado", 7, 14_700.0)
        sessao("s3", "", "Mesa de sexta", 21, 9_480.0)
        r.acervo.salva("s1", t)
        r.acervo.muda("s1") { it.copy(etapa = Etapa.Pronta, pessoas = 5, marcas = listOf(4345.0, 7535.0, 12_068.0)) }
        r.acervo.muda("s2") { it.copy(etapa = Etapa.Transcrevendo, transcrito = 6321.0) }
        r._andamento.value = Andamento("s2", Etapa.Transcrevendo, 6321.0, 14_700.0, 2_700.0)
        return r
    }
}

/** Entrega 41 min 55 s de som de uma vez e os 23 s finais depois que a tela abriu, para a onda se encher. */
private class MicrofoneAdiantado(resto: Aparelho, private val aberta: CountDownLatch) : Aparelho by resto {
    override fun microfone() = object : Microfone {
        var n = 0
        override fun le(destino: ShortArray): Int {
            if (n >= 25_380) { Thread.sleep(20); return 0 }
            if (n >= 25_150) { aberta.await(); Thread.sleep(4) }
            destino.fill(volume(n++))
            return destino.size
        }
        override fun close() = Unit
    }
}

private fun como(nome: String, escuro: Boolean) = if (escuro) "$nome-escuro" else nome

private fun guarda(nome: String, imagem: Image) =
    File("build/telas/doc/$nome.webp").also { it.parentFile.mkdirs() }.writeBytes(imagem.encodeToData(EncodedImageFormat.WEBP, 90)!!.bytes)

/** Cantos redondos e borda. No celular, o lugar da barra de cima e o da de baixo ficam vazios, com a cor da tela. */
private fun emoldura(tela: ImageBitmap, escuro: Boolean, computador: Boolean): Image {
    val b = tela.asSkiaBitmap()
    val (borda, raio, cima, baixo) = if (computador) listOf(4f, 28f, 0f, 0f) else listOf(18f, 80f, 56f, 36f)
    val l = tela.width + borda * 2
    val a = tela.height + borda * 2 + cima + baixo
    val s = Surface.makeRasterN32Premul(l.toInt(), a.toInt())
    fun cor(c: Int) = Paint().apply { color = c }
    s.canvas.drawRRect(RRect.makeXYWH(0f, 0f, l, a, raio), cor(if (escuro) 0xFF3B4870.toInt() else if (computador) 0xFFC3CBDA.toInt() else 0xFF18213A.toInt()))
    s.canvas.clipRRect(RRect.makeXYWH(borda, borda, l - borda * 2, a - borda * 2, raio - borda), true)
    s.canvas.drawRect(Rect.makeWH(l, a / 2), cor(b.getColor(4, 4)))
    s.canvas.drawRect(Rect.makeXYWH(0f, a / 2, l, a / 2), cor(b.getColor(4, tela.height - 4)))
    s.canvas.drawImage(Image.makeFromBitmap(b), borda, borda + cima)
    return s.makeImageSnapshot()
}

private fun celularNaFrente(janela: Image, celular: Image): Image {
    val (l, a) = 620f to 620f * celular.height / celular.width
    val s = Surface.makeRasterN32Premul(janela.width + 460, 1560)
    s.canvas.drawImage(janela, 460f, 0f)
    s.canvas.drawRRect(RRect.makeXYWH(4f, 206f, l - 8, a - 16, 58f), Paint().apply { color = 0x780A1028; maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, 24f) })
    s.canvas.drawImageRect(celular, Rect.makeWH(celular.width.toFloat(), celular.height.toFloat()), Rect.makeXYWH(0f, 190f, l, a), SamplingMode.MITCHELL, null, true)
    return s.makeImageSnapshot()
}

/** Volume de fala no pedaço [i]: sobe, desce e às vezes some. */
private fun volume(i: Int) = Random(i).let { a -> (30_000 * 10.0.pow(-(if (a.nextInt(9) == 0) 2.2 else a.nextDouble(0.05, 1.1)))).toInt().toShort() }

private const val DURACAO = 13_328.0

/** O que a história tem de importante, no segundo em que acontece. */
private val CENAS = listOf(
    6 to (1 to "Da última vez, vocês deixaram a Costa de Ormuã com a promessa de voltar antes da lua nova."),
    15 to (2 to "E com a carta da Ordem do Sal, que ninguém abriu ainda."),
    21 to (3 to "Eu queria ter aberto."),
    372 to (1 to "Vocês chegam ao Farol de Sarn. A luz está apagada há três noites."),
    2320 to (1 to "O Tadeu fala baixo: a Ordem do Sal levou o óleo do farol. E entrega a corda para a Ilka."),
    4331 to (1 to "A ponte cede. Do outro lado, alguém apaga a lanterna."),
    4340 to (2 to "Se a ponte caiu, a gente desce pelo poço de Ormuã."),
    4346 to (4 to "Não tem corda. [inaudível] e eu não vou na frente."),
    4353 to (3 to "Eu tenho a corda que o Tadeu deu para a Ilka no farol."),
    4361 to (1 to "Vinte metros, já meio puída. Quem desce primeiro testa destreza."),
    4370 to (5 to "Alguém quer mais refrigerante antes de rolar?"),
    4376 to (2 to "Eu desço. Dezessete."),
    4381 to (1 to "Você chega ao fundo e ouve o sino do Farol de Sarn."),
    7520 to (1 to "No fundo do poço tem uma porta de ferro, com o símbolo da Ordem do Sal."),
    7528 to (4 to "A gente não abre isso hoje."),
    7532 to (2 to "Concordo. Marca a porta no mapa e volta para falar com a Ilka."),
    7540 to (3 to "Recolhe a corda, que a gente precisa dela na volta."),
    12_060 to (1 to "Quando vocês saem do poço, a lanterna do outro lado está acesa de novo."),
    13_310 to (3 to "Semana que vem eu chego às oito."),
)

private val MIUDAS = listOf(
    1 to "O vento aumenta e a areia começa a entrar pelas frestas da porta, então vocês têm pouco tempo para decidir o que fazer.",
    1 to "Quem está na frente rola percepção. Quem está atrás pode ajudar, se disser o que está procurando.",
    1 to "Ele olha para vocês, olha para o mar e responde que ninguém passa por ali depois que escurece.",
    1 to "Do lado de dentro tem uma mesa virada, dois bancos e uma escada que desce para um lugar sem luz nenhuma.",
    1 to "Pode ser. Isso custa a sua ação inteira, e você fica exposta até o próximo turno.",
    2 to "Eu quero olhar o chão antes de entrar, para ver se tem marca de bota.",
    2 to "Tirei doze, com o bônus dá quinze.",
    2 to "Se eles vierem pela escada, eu seguro a porta e vocês saem pela janela.",
    3 to "Dá para subir no telhado por fora?",
    3 to "Eu não confio nele. Alguém mais percebeu que ele não respondeu a pergunta?",
    3 to "Vou guardar a magia para depois, porque ainda tem a noite inteira.",
    4 to "Fico de olho no corredor enquanto vocês conversam.",
    4 to "Posso usar o escudo para cobrir nós dois?",
    5 to "Passa o dado vermelho, por favor.",
)
private val COM_NOME = listOf(
    1 to "A Ilka espera na porta, com a capa molhada, e pergunta se vocês trouxeram o que ela pediu.", 2 to "A gente avisa a Ilka antes de descer.", 3 to "O mapa de Ormuã não mostra essa parte da costa.",
    1 to "Todo pescador de Ormuã conhece essa história, e nenhum gosta de contar.", 4 to "Do Farol de Sarn dá para ver o porto?", 3 to "O Tadeu sabia disso e não falou nada.", 2 to "Isso tem cara de Ordem do Sal.",
)

/** A noite inteira: as cenas no lugar certo e, entre elas, conversa de mesa no ritmo de 17 letras por segundo, com um intervalo de 12 minutos. */
private fun noite(): Transcricao {
    val acaso = Random(7)
    fun fala(ini: Double, dita: Pair<Int, String>) = Fala(ini, ini + dita.second.length / 17.0 + 0.6, dita.second, dita.first)
    val falas = CENAS.map { (em, dita) -> fala(em.toDouble(), dita) }.toMutableList()
    var agora = 24.0
    while (agora < DURACAO - 20) {
        if (agora in 6600.0..7320.0) agora = 7320.0
        val f = fala(agora, if (acaso.nextInt(22) == 0) COM_NOME.random(acaso) else MIUDAS.random(acaso))
        val proxima = CENAS.firstOrNull { it.first > agora }?.first ?: Int.MAX_VALUE
        // Quatro segundos antes e doze depois do começo de uma cena ficam só para ela.
        if (f.fim > proxima - 1) { agora = CENAS.last { it.first - proxima < 60 }.first + 12.0; continue }
        falas += f
        agora = f.fim + acaso.nextDouble(0.1, 0.9)
    }
    return Transcricao(listOf("Mestre", "Bia", "Caio", "Duda", null).mapIndexed { i, nome -> Pessoa(i + 1, nome) }, falas.sortedBy { it.ini })
}

private fun Rolou.devolve(f: Funcao, resposta: String) =
    File(acervo.pasta("s1"), "${f.name.lowercase()}.jsonl").writeText(json.encodeToString(Feita(acervo.transcricao("s1")!!.falas.lastIndex, objetoDe(resposta))) + "\n")

/** O que uma LLM devolveria para as [CENAS]. */
private fun resumoNarrativo(r: Rolou): String {
    val falas = r.acervo.transcricao("s1")!!.falas
    fun em(segundo: Int) = falas.indexOfFirst { it.ini == segundo.toDouble() }
    return """{
"acontecimentos":[{"fala":${em(372)},"texto":"O grupo chega ao Farol de Sarn e encontra a luz apagada há três noites."},
{"fala":${em(2320)},"texto":"Tadeu conta que a Ordem do Sal levou o óleo do farol e entrega uma corda a Ilka."},
{"fala":${em(4331)},"texto":"A ponte cede, e alguém do outro lado apaga a lanterna."},
{"fala":${em(4376)},"texto":"Pessoa 2 desce primeiro pelo poço de Ormuã e ouve o sino do farol lá embaixo."},
{"fala":${em(7520)},"texto":"No fundo do poço, o grupo encontra uma porta de ferro com o símbolo da Ordem do Sal."}],
"npcs":[{"fala":${em(2320)},"nome":"Tadeu","texto":"Sabe quem levou o óleo do farol."},{"fala":${em(2320)},"nome":"Ilka","texto":"Recebeu a corda de Tadeu."}],
"lugares_e_itens":[{"fala":${em(15)},"nome":"Carta da Ordem do Sal","texto":"Continua fechada."},{"fala":${em(4361)},"nome":"Corda","texto":"Vinte metros, já meio puída."}],
"decisoes":[{"fala":${em(7528)},"texto":"Deixar a porta de ferro para outro dia e voltar para falar com Ilka."}],
"pontas_soltas":[{"fala":${em(4331)},"texto":"Quem apagou a lanterna do outro lado?"},{"fala":${em(12_060)},"texto":"A lanterna está acesa de novo quando o grupo sai do poço."}],
"fora_do_jogo":[{"fala":${em(4370)},"texto":"Refrigerante."},{"fala":${em(13_310)},"texto":"Pessoa 3 chega às oito na semana que vem."}]}"""
}
