package io.github.yure_ks.kscash.rede;

import io.github.yure_ks.kscash.nucleo.CaixaDeAvisos;
import net.minecraft.network.FriendlyByteBuf;

/** Um aviso para mostrar no canto da tela, com ou sem o telefone. */
public record AvisoNovo(CaixaDeAvisos.Aviso aviso) {
    public void escrever(FriendlyByteBuf dados) {
        EstadoDoTelefone.escreverAviso(dados, aviso);
    }

    public static AvisoNovo ler(FriendlyByteBuf dados) {
        return new AvisoNovo(EstadoDoTelefone.lerAviso(dados));
    }
}
