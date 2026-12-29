package io.github.yure_ks.kscash.rede;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Do servidor para o cliente.
 *
 * @param abrir true para abrir a tela; false só atualiza uma tela já aberta
 */
public record RespostaDoTelefone(boolean abrir, EstadoDoTelefone estado) {
    public void escrever(FriendlyByteBuf dados) {
        dados.writeBoolean(abrir);
        estado.escrever(dados);
    }

    public static RespostaDoTelefone ler(FriendlyByteBuf dados) {
        return new RespostaDoTelefone(dados.readBoolean(), EstadoDoTelefone.ler(dados));
    }
}
