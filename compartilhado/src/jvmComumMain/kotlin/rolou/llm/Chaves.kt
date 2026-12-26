package rolou.llm

import java.io.File
import java.io.IOException
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import rolou.dados.gravaInteiro
import rolou.dados.json

/** Uma chave de API guardada. [cifrada] só abre com a chave mestra, que fica no cofre do sistema; [fim] são os 4 últimos caracteres. */
@Serializable
data class Chave(val id: String, val provedor: Provedor, val apelido: String, val fim: String, val cifrada: String) {
    val rotulo get() = if (this == LOCAL) provedor.nome else "${provedor.nome}, $apelido"
}

/** Quem não precisa de chave entra na escolha de provedor do mesmo jeito que as chaves. */
val LOCAL = Chave("local", Provedor.Local, "", "", "")

/** O cofre do sistema não abriu, ou abriu com outra chave mestra. */
class CofreFechado(causa: Throwable? = null) : IOException("O cofre de chaves não abriu", causa)

private const val IV = 12

/** Chaves de API cifradas em AES-GCM. O texto aberto só existe durante o envio. [endereco] muda só nos testes. */
class Chaves(private val arquivo: File, private val mestra: (cria: Boolean) -> SecretKey, private val endereco: (Provedor) -> String = Provedor::endereco) {
    private val _lista = MutableStateFlow(runCatching { json.decodeFromString<List<Chave>>(arquivo.readText()) }.getOrDefault(emptyList()))
    val lista: StateFlow<List<Chave>> = _lista.asStateFlow()
    private val _fechado = MutableStateFlow(false)
    /** O cofre recusou na última tentativa. */
    val fechado: StateFlow<Boolean> = _fechado.asStateFlow()

    @Synchronized
    fun cadastra(provedor: Provedor, apelido: String, segredo: String): Chave {
        val nova = Chave(UUID.randomUUID().toString(), provedor, apelido, segredo.takeLast(4), "")
        val pronta = nova.copy(cifrada = Base64.getEncoder().encodeToString(noCofre { cifra(nova, null).run { iv + doFinal(segredo.toByteArray()) } }))
        troca(_lista.value + pronta)
        return pronta
    }

    @Synchronized
    fun apaga(id: String) = troca(_lista.value.filter { it.id != id })

    fun conta(p: Provedor, segredo: String) = Conta(p, segredo, endereco(p))
    fun conta(c: Chave) = conta(c.provedor, if (c == LOCAL) "" else abre(c))

    private fun abre(c: Chave): String = noCofre {
        val b = Base64.getDecoder().decode(c.cifrada)
        cifra(c, b.copyOf(IV)).doFinal(b, IV, b.size - IV).decodeToString()
    }

    // O dono da chave entra na conta: trocar o provedor no arquivo não faz a chave ir para outro servidor.
    private fun cifra(c: Chave, iv: ByteArray?) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        if (iv == null) init(Cipher.ENCRYPT_MODE, mestra(true)) else init(Cipher.DECRYPT_MODE, mestra(false), GCMParameterSpec(128, iv))
        updateAAD("${c.id} ${c.provedor}".toByteArray())
    }

    // Cada sistema falha com um tipo de erro diferente, e todos querem dizer a mesma coisa para quem usa.
    private fun <T> noCofre(faz: () -> T): T = try { faz().also { _fechado.value = false } } catch (e: Exception) { _fechado.value = true; throw CofreFechado(e) }

    private fun troca(novas: List<Chave>) {
        arquivo.gravaInteiro(json.encodeToString(novas))
        _lista.value = novas
    }
}
