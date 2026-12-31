package io.github.yure_ks.kscash.rede;

import net.minecraft.network.FriendlyByteBuf;

/** O que o servidor manda o caixa eletrônico mostrar. */
public record RespostaDoCaixa(Tipo tipo, EstadoDoTelefone estado) {
    /** FECHAR: o jogador se afastou ou o caixa não está mais lá. */
    public enum Tipo { ABRIR, ATUALIZAR, FECHAR }

    public void escrever(FriendlyByteBuf dados) {
        dados.writeEnum(tipo);
        estado.escrever(dados);
    }

    public static RespostaDoCaixa ler(FriendlyByteBuf dados) {
        return new RespostaDoCaixa(dados.readEnum(Tipo.class), EstadoDoTelefone.ler(dados));
    }
}
